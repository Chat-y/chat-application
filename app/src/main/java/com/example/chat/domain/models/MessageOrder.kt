package com.example.chat.domain.models

/**
 * How a conversation's messages are ordered (14 Dec 2026).
 *
 * Ordering used to be `createdAt` alone. An optimistic row carries the DEVICE clock while every
 * fetched row carries the server's, so a phone running a few minutes fast showed its own message
 * below the reply it had already received. The server assigns each stored message a per-room
 * monotonic `seq`, and that is what orders a conversation now.
 *
 * Three cases, all of them total and transitive, which is what makes this safe to sort with:
 *  - sequenced rows (anything the server returned) order by `seq`, then time, then id;
 *  - unsequenced pending rows (the user just typed them; no server id yet) go last, because they are
 *    the newest thing in the conversation by construction - the outbox is FIFO per conversation;
 *  - unsequenced settled rows are legacy cache written before this build, so they keep their time
 *    order and are merged with the sequenced rows rather than jumping to the end on upgrade.
 *
 * Rows written before this build have no `seq` until their room is fetched again; they keep the order
 * they already had on screen in the meantime.
 */
object MessageOrder {

    fun isPending(message: ChatMessage): Boolean =
        message.id.startsWith("temp_") ||
            message.deliveryState == DeliveryState.sending ||
            message.deliveryState == DeliveryState.queued

    private val bySeq = compareBy<ChatMessage>({ it.serverSeq }, { it.createdAt }, { it.id })
    private val byTime = compareBy<ChatMessage>({ it.createdAt }, { it.id })

    fun sorted(messages: List<ChatMessage>): List<ChatMessage> {
        if (messages.size <= 1) return messages
        val sequenced = ArrayList<ChatMessage>(messages.size)
        val legacy = ArrayList<ChatMessage>(messages.size)
        val pending = ArrayList<ChatMessage>()
        for (message in messages) {
            when {
                message.serverSeq != null -> sequenced.add(message)
                isPending(message) -> pending.add(message)
                else -> legacy.add(message)
            }
        }
        sequenced.sortWith(bySeq)
        legacy.sortWith(byTime)
        pending.sortWith(byTime)
        val merged = ArrayList<ChatMessage>(messages.size)
        var s = 0
        var l = 0
        // Stable merge of the two groups on the timestamp they already agree on.
        while (s < sequenced.size && l < legacy.size) {
            if (legacy[l].createdAt.isBefore(sequenced[s].createdAt)) merged.add(legacy[l++])
            else merged.add(sequenced[s++])
        }
        while (s < sequenced.size) merged.add(sequenced[s++])
        while (l < legacy.size) merged.add(legacy[l++])
        merged.addAll(pending)
        return merged
    }

    fun sortInPlace(messages: MutableList<ChatMessage>) {
        val ordered = sorted(messages)
        if (ordered === messages) return
        messages.clear()
        messages.addAll(ordered)
    }
}
