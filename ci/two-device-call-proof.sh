#!/usr/bin/env bash
# two-device-call-proof.sh - CI-only. Two emulators, two throwaway accounts created here,
# live backend. No secrets, nothing to configure.
#
# What it proves, and only this:
#   - the call signalling (offer/answer) completed: the incoming call appeared on B and B answered,
#   - both devices report inbound RTP bytes climbing, read from WebRTC getStats through the
#     debug-only ChatyRtp log line,
#   - nothing about audio: the emulators run with -no-audio and no audio claim is made,
#   - nothing about mobile data: two emulators on one host share a friendly network.
#
# Accounts: /auth/register creates a user and returns a session immediately. Email verification
# is issued but never gates the account (app/routers/auth.py register), so a throwaway address is
# enough. Both accounts are deleted at the end unless KEEP_ACCOUNTS=1.
#
# Usage: two-device-call-proof.sh <apk> <serial-a> <serial-b>
set -uo pipefail

APK="${1:?usage: two-device-call-proof.sh <apk> <serial-a> <serial-b>}"
SER_A="${2:?missing serial A}"
SER_B="${3:?missing serial B}"
API="${CHATY_API:-https://api.chat.logybyte.in}"

PKG="com.logybyte.chaty"
ACTIVITY="com.example.chat.MainActivity"
OUT="call-proof-evidence"
mkdir -p "$OUT"
VERDICT="$OUT/verdict.txt"
: > "$VERDICT"

log() { echo "$*" | tee -a "$VERDICT"; }
shot() { local s=$1 name=$2 dir="$OUT/$1"; mkdir -p "$dir"; adb -s "$s" exec-out screencap -p > "$dir/$name.png" 2>/dev/null; adb -s "$s" exec-out uiautomator dump /dev/tty 2>/dev/null | tr -d '\r' > "$dir/$name.xml" || true; log "shot $s $name"; }
ui_dump() { adb -s "$1" exec-out uiautomator dump /dev/tty 2>/dev/null | tr -d '\r'; }
has_text() { ui_dump "$1" | grep -q -- "$2"; }

tap_text() { # serial text
  local s=$1 want=$2 tmp="$OUT/.ui.xml"
  ui_dump "$s" > "$tmp"
  python3 - "$want" "$tmp" "$s" <<'PY'
import sys, re, subprocess
want, path, serial = sys.argv[1], sys.argv[2], sys.argv[3]
xml = open(path, errors='ignore').read()
def attr(n, a):
    m = re.search(a + '="([^"]*)"', n)
    return m.group(1) if m else ''
def center(b):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', b)
    if not m: return None
    x1, y1, x2, y2 = map(int, m.groups())
    return ((x1 + x2) // 2, (y1 + y2) // 2)
exact, partial = [], []
for n in re.findall(r'<node[^>]*>', xml):
    t, d, b = attr(n, 'text'), attr(n, 'content-desc'), attr(n, 'bounds')
    if not b: continue
    if t == want or d == want:
        rank = 0 if attr(n, 'class') == 'android.widget.EditText' else (1 if d == want else (2 if attr(n, 'clickable') == 'true' else 3))
        exact.append((rank, b))
    elif want in t or want in d:
        partial.append((4, b))
for cand in (exact, partial):
    if cand:
        c = center(sorted(cand)[0][1])
        if c:
            subprocess.run(['adb', '-s', serial, 'shell', 'input', 'tap', str(c[0]), str(c[1])])
            print('TAPPED', want, c); sys.exit(0)
print('NOTFOUND', want); sys.exit(1)
PY
}

wait_for_text() { local s=$1 want=$2 t=${3:-40} i=0; while [ $i -lt "$t" ]; do has_text "$s" "$want" && return 0; sleep 2; i=$((i + 2)); done; return 1; }

wait_for_any() { # serial timeout_s text...
  local s=$1 t=$2; shift 2; local i=0 w
  while [ $i -lt "$t" ]; do
    for w in "$@"; do has_text "$s" "$w" && { echo "$w"; return 0; }; done
    sleep 2; i=$((i + 2))
  done
  return 1
}

# The audio call action sits in the chat header; some layouts move it into the overflow.
place_call() {
  local s=$1 m
  tap_text "$s" "Voice call" > /dev/null && return 0
  for m in "More options" "More" "Chat options"; do
    if tap_text "$s" "$m" > /dev/null; then
      sleep 2
      tap_text "$s" "Voice call" > /dev/null && return 0
      adb -s "$s" shell input keyevent 4
    fi
  done
  return 1
}

# --- accounts -------------------------------------------------------------------------------
RAND="$(date +%s)$RANDOM"
UA="callproof${RAND}a"
UB="callproof${RAND}b"
PA="$(tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 24)"
PB="$(tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 24)"
PH_A="+9155$(printf '%08d' $(( RAND % 100000000 )))"
PH_B="+9156$(printf '%08d' $(( (RAND / 7) % 100000000 )))"
TOKEN_A=""; TOKEN_B=""; UID_A=""; UID_B=""; ROOM=""

register_account() { # username password phone -> echoes nothing, sets TOKEN_x/UID_x by name
  local u=$1 p=$2 ph=$3 body code
  body="$(mktemp)"
  printf '{"phoneNumber":"%s","email":"%s@example.com","username":"%s","password":"%s","full_name":"%s"}' \
    "$ph" "$u" "$u" "$p" "$u" > "$body"
  code=$(curl -sS -o "$OUT/register-$u.json" -w '%{http_code}' -X POST "$API/auth/register" \
    -H 'Content-Type: application/json' --data @"$body")
  rm -f "$body"
  if [ "$code" != "200" ]; then
    log "REGISTER FAILED for $u: http=$code"
    head -c 300 "$OUT/register-$u.json" >> "$VERDICT"; echo >> "$VERDICT"
    return 1
  fi
  echo "$code"
}

log "=== creating two throwaway accounts on $API"
if ! register_account "$UA" "$PA" "$PH_A" > /dev/null; then log "ABORT"; exit 1; fi
TOKEN_A=$(jq -r '.data.token // empty' "$OUT/register-$UA.json")
UID_A=$(jq -r '.data.user.id // .data.user.uid // empty' "$OUT/register-$UA.json")
if ! register_account "$UB" "$PB" "$PH_B" > /dev/null; then log "ABORT"; exit 1; fi
TOKEN_B=$(jq -r '.data.token // empty' "$OUT/register-$UB.json")
UID_B=$(jq -r '.data.user.id // .data.user.uid // empty' "$OUT/register-$UB.json")
if [ -z "$TOKEN_A" ] || [ -z "$TOKEN_B" ] || [ -z "$UID_B" ]; then log "ABORT: registration returned no session"; exit 1; fi
log "accounts: A=$UA B=$UB (email unverified, not gated)"

# One direct room with one message, so both apps open Home on a real conversation row and the
# run does not depend on the in-app user search.
printf '{"recipient_id":"%s"}' "$UID_B" > "$OUT/room.json"
ROOM=$(curl -sS -X POST "$API/chat/rooms/direct" -H "Authorization: Bearer $TOKEN_A" \
  -H 'Content-Type: application/json' --data @"$OUT/room.json" | jq -r '.data.id // empty')
if [ -n "$ROOM" ]; then
  printf '{"content":"call proof setup","msg_type":"text"}' > "$OUT/msg.json"
  curl -sS -o "$OUT/msg-sent.json" -X POST "$API/chat/rooms/$ROOM/messages" \
    -H "Authorization: Bearer $TOKEN_A" -H 'Content-Type: application/json' --data @"$OUT/msg.json" > /dev/null
  log "direct room ready: $ROOM"
else
  log "WARN: could not pre-create the direct room; falling back to the in-app search"
fi

# --- devices --------------------------------------------------------------------------------
install_apk() {
  adb -s "$1" install -r "$APK" > "$OUT/install-$1.log" 2>&1
  grep -q Success "$OUT/install-$1.log" || { log "INSTALL FAILED on $1"; return 1; }
  log "installed on $1"
}

login() { # serial user pass tag
  local s=$1 user=$2 pass=$3 tag=$4 i=0
  adb -s "$s" shell pm clear "$PKG" > /dev/null 2>&1
  adb -s "$s" shell am start -W -n "$PKG/$ACTIVITY" > /dev/null 2>&1
  sleep 8
  shot "$s" "01-start-$tag"
  tap_text "$s" "Log In" > /dev/null || { log "LOGIN FAIL $tag: no Log In button"; return 1; }
  sleep 2
  tap_text "$s" "Normal" > /dev/null || log "note $tag: no Normal capsule"
  sleep 1
  tap_text "$s" "Email or username" > /dev/null || { log "LOGIN FAIL $tag: no identifier field"; return 1; }
  sleep 1
  adb -s "$s" shell input text "$user"
  adb -s "$s" shell input keyevent 4
  sleep 1
  tap_text "$s" "Password" > /dev/null || { log "LOGIN FAIL $tag: no password field"; return 1; }
  sleep 1
  adb -s "$s" shell input text "$pass"
  sleep 1
  adb -s "$s" shell input keyevent 4
  sleep 1
  tap_text "$s" "Log In" > /dev/null || { log "LOGIN FAIL $tag: no submit"; return 1; }
  while [ $i -lt 60 ]; do
    if has_text "$s" "Tasks" && has_text "$s" "Settings"; then shot "$s" "02-home-$tag"; log "LOGIN OK $tag"; return 0; fi
    sleep 2; i=$((i + 2))
  done
  shot "$s" "02-home-$tag"
  log "LOGIN FAIL $tag: never reached Home"
  return 1
}

open_chat_with() { # serial peer_username
  local s=$1 peer=$2 label
  tap_text "$s" "$peer" > /dev/null && { log "opened the $peer conversation on $s"; sleep 3; return 0; }
  for label in "New chat" "New Chat" "Start chat"; do
    if tap_text "$s" "$label" > /dev/null; then
      sleep 2
      tap_text "$s" "Search" > /dev/null || true
      adb -s "$s" shell input text "$peer"
      sleep 3
      tap_text "$s" "$peer" > /dev/null && { log "opened $peer via $label on $s"; sleep 3; return 0; }
    fi
  done
  shot "$s" "03-no-chat"
  log "CHAT FAIL on $s: could not open a conversation with $peer"
  return 1
}

rtp_series() { adb -s "$1" logcat -d -s ChatyRtp 2>/dev/null | grep -o 'received=[0-9]*' | cut -d= -f2; }

log "=== two-device call proof"
install_apk "$SER_A" || { log "ABORT"; exit 1; }
install_apk "$SER_B" || { log "ABORT"; exit 1; }
adb -s "$SER_A" logcat -c; adb -s "$SER_B" logcat -c

login "$SER_A" "$UA" "$PA" "A" || { log "ABORT"; exit 1; }
login "$SER_B" "$UB" "$PB" "B" || { log "ABORT"; exit 1; }

open_chat_with "$SER_A" "$UB" || { log "ABORT"; exit 1; }

adb -s "$SER_A" shell 'screenrecord --time-limit 90 /sdcard/call-A.mp4' > /dev/null 2>&1 &
adb -s "$SER_B" shell 'screenrecord --time-limit 90 /sdcard/call-B.mp4' > /dev/null 2>&1 &

log "=== A places the call"
shot "$SER_A" "04-before-call"
place_call "$SER_A" || { log "CALL FAIL: no Voice call action on A"; shot "$SER_A" "04-no-call-button"; }

log "=== B waits for the incoming call"
SIGNALING="no"
if RING_LABEL="$(wait_for_any "$SER_B" 45 "Answer" "Accept" "Incoming call")"; then
  SIGNALING="yes"; shot "$SER_B" "05-ringing"; log "incoming call screen showed: $RING_LABEL"
  tap_text "$SER_B" "Answer" > /dev/null || tap_text "$SER_B" "Accept" > /dev/null || true
  log "=== B answered"
  for i in 1 2 3 4 5 6; do
    sleep 3
    shot "$SER_A" "06-after-answer-$i"
    shot "$SER_B" "06-after-answer-$i"
  done
else
  shot "$SER_B" "05-no-ring"
fi

sleep 5
adb -s "$SER_A" logcat -d -s ChatyRtp > "$OUT/rtp-A.log" 2>/dev/null || true
adb -s "$SER_B" logcat -d -s ChatyRtp > "$OUT/rtp-B.log" 2>/dev/null || true
adb -s "$SER_A" logcat -d > "$OUT/logcat-A.txt" 2>&1 || true
adb -s "$SER_B" logcat -d > "$OUT/logcat-B.txt" 2>&1 || true
adb -s "$SER_A" shell pkill -2 screenrecord > /dev/null 2>&1 || true
adb -s "$SER_B" shell pkill -2 screenrecord > /dev/null 2>&1 || true
sleep 3
adb -s "$SER_A" pull /sdcard/call-A.mp4 "$OUT/call-A.mp4" > /dev/null 2>&1 || true
adb -s "$SER_B" pull /sdcard/call-B.mp4 "$OUT/call-B.mp4" > /dev/null 2>&1 || true

# The call is still up on both devices at this point. End it so the notification part starts
# from a normal conversation, not from a call screen.
log "=== ending the call"
tap_text "$SER_A" "End call" > /dev/null || tap_text "$SER_A" "Hang up" > /dev/null || adb -s "$SER_A" shell input keyevent 4 > /dev/null 2>&1
sleep 2
tap_text "$SER_B" "End call" > /dev/null || tap_text "$SER_B" "Hang up" > /dev/null || adb -s "$SER_B" shell input keyevent 4 > /dev/null 2>&1
sleep 3
shot "$SER_A" "06b-after-call"
shot "$SER_B" "06b-after-call"

# --- notifications ---------------------------------------------------------------------------
# Checked preconditions, never assumed. If any fails, the notification part is reported as
# BLOCKED with the reason in the verdict; it is not skipped silently.
NOTIF_BLOCKED=""
gms_present() { adb -s "$1" shell pm list packages 2>/dev/null | tr -d '\r' | grep -q "package:com.google.android.gms"; }
if [ "${GOOGLE_SERVICES_PRESENT:-0}" != "1" ]; then
  NOTIF_BLOCKED="the APK was built without google-services.json, so it is not FCM-capable"
elif ! gms_present "$SER_A" || ! gms_present "$SER_B"; then
  NOTIF_BLOCKED="Google Play services is not installed on the emulator image"
fi

notification_present() { # serial expected_text
  adb -s "$1" shell dumpsys notification --noredact 2>/dev/null | tr -d '\r' | grep -q -- "$2"
}

notif_case() { # label receiver_serial sender_serial receiver_username home|kill
  local label=$1 rs=$2 ss=$3 peer=$4 mode=$5 text i=0 found=no
  if [ "$mode" = "kill" ]; then
    # Closest scriptable equivalent of swiping the app out of recents: the process and its
    # sockets are gone, so only a real push can bring it back.
    adb -s "$rs" shell am force-stop "$PKG" > /dev/null 2>&1
  else
    adb -s "$rs" shell input keyevent 3 > /dev/null 2>&1
  fi
  sleep 3
  text="proof ${label} $RANDOM"
  open_chat_with "$ss" "$peer" || { log "NOTIF FAIL $label: sender could not open the chat"; return 1; }
  adb -s "$ss" shell input text "$text"
  sleep 1
  tap_text "$ss" "Send" > /dev/null || adb -s "$ss" shell input keyevent 66
  shot "$ss" "07-sent-$label"
  while [ $i -lt 30 ]; do
    if notification_present "$rs" "$text"; then found=yes; break; fi
    sleep 2; i=$((i + 2))
  done
  shot "$rs" "08-notif-$label"
  adb -s "$rs" shell cmd statusbar expand-notifications > /dev/null 2>&1 || true
  sleep 2
  shot "$rs" "09-shade-$label"
  if [ "$found" = "no" ]; then
    adb -s "$rs" shell cmd statusbar collapse > /dev/null 2>&1 || true
    log "NOTIF FAIL $label: no notification appeared within 30 seconds"
    return 1
  fi
  if ! tap_text "$rs" "$text" > /dev/null; then
    tap_text "$rs" "$peer" > /dev/null || true
  fi
  sleep 4
  shot "$rs" "10-opened-$label"
  if has_text "$rs" "$text"; then
    log "NOTIF OK $label: notification appeared and tapping it opened that conversation"
    return 0
  fi
  log "NOTIF FAIL $label: notification appeared but the tap did not open that conversation"
  return 1
}

NOTIF_BG="not run"
NOTIF_KILLED="not run"
if [ -z "$NOTIF_BLOCKED" ]; then
  notif_case background "$SER_A" "$SER_B" "$UA" home && NOTIF_BG="pass" || NOTIF_BG="fail"
  notif_case recents-killed "$SER_A" "$SER_B" "$UA" kill && NOTIF_KILLED="pass" || NOTIF_KILLED="fail"
else
  log "NOTIFICATIONS BLOCKED: $NOTIF_BLOCKED"
fi

python3 - "$OUT" "$SIGNALING" "$UA" "$UB" "$ROOM" "$NOTIF_BG" "$NOTIF_KILLED" "$NOTIF_BLOCKED" <<'PY' | tee -a "$VERDICT"
import sys, pathlib, re
out, signaling, ua, ub, room, notif_bg, notif_killed, notif_blocked = sys.argv[1:9]
def series(p):
    f = pathlib.Path(out) / p
    return [int(x) for x in re.findall(r'received=(\d+)', f.read_text(errors='ignore'))] if f.exists() else []
sa, sb = series('rtp-A.log'), series('rtp-B.log')
def verdict(s):
    return 'yes' if len(s) > 1 and s[-1] > s[0] and s[-1] > 0 else 'no'
print('')
print('RESULT')
print('  accounts created in-job:', ua, '/', ub, '(deleted at the end unless KEEP_ACCOUNTS=1)')
print('  direct room:', room or 'not pre-created')
print('  signalling offer and answer exchanged:', signaling)
print('  A inbound RTP bytes climbing:', verdict(sa), '(samples %d, first %d, last %d)' % (len(sa), sa[0] if sa else 0, sa[-1] if sa else 0))
print('  B inbound RTP bytes climbing:', verdict(sb), '(samples %d, first %d, last %d)' % (len(sb), sb[0] if sb else 0, sb[-1] if sb else 0))
print('  microphone tested: no (emulators run with -no-audio; no audio claim is made)')
if notif_blocked:
    print('  notification, app in background: BLOCKED -', notif_blocked)
    print('  notification, app killed from recents: BLOCKED -', notif_blocked)
else:
    print('  notification, app in background: %s' % notif_bg)
    print('  notification, app killed from recents: %s' % notif_killed)
print('  network: two emulators on one host share a friendly network; this does not prove the mobile-data case')
PY

if [ "${KEEP_ACCOUNTS:-0}" != "1" ]; then
  log "=== deleting the two test accounts"
  for pair in "$UA:$TOKEN_A:$PA" "$UB:$TOKEN_B:$PB"; do
    u=${pair%%:*}; rest=${pair#*:}; t=${rest%%:*}; p=${rest#*:}
    printf '{"password":"%s"}' "$p" > "$OUT/del.json"
    code=$(curl -sS -o /dev/null -w '%{http_code}' -X POST "$API/auth/delete-account" \
      -H "Authorization: Bearer $t" -H 'Content-Type: application/json' --data @"$OUT/del.json")
    log "delete $u: http=$code"
  done
  rm -f "$OUT/del.json" "$OUT/register-$UA.json" "$OUT/register-$UB.json"
fi

log "=== evidence in $OUT"
