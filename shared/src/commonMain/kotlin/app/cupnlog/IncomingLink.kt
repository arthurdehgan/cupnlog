package app.cupnlog

/**
 * An incoming deep link with a sequence number, so every consumer can dedup.
 * Lives in common code: platform entry points (Android MainActivity via the
 * application holder, iOS via URL handling) post these to the view model.
 */
data class IncomingLink(val seq: Long, val text: String)
