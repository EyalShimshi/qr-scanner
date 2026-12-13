package io.github.eyalshimshi.qrscanner.create

/** A phone number or an email address, and how the contact marks it. */
data class PickedValue(val value: String, val primary: Boolean = false, val mobile: Boolean = false)

/**
 * A contact chosen from the phone's contacts for Create → Contact (SPEC.md D-30), as Android's
 * contacts provider describes it. Without the contacts permission only [displayName] is known.
 */
data class PickedContact(
    val displayName: String? = null,
    val givenName: String? = null,
    val middleName: String? = null,
    val familyName: String? = null,
    val phones: List<PickedValue> = emptyList(),
    val emails: List<PickedValue> = emptyList(),
    val company: String? = null,
    val jobTitle: String? = null,
    val address: String? = null,
    val website: String? = null,
    val note: String? = null,
) {
    /** The editor's Contact fields. Fields the contact doesn't have are emptied, so nothing is left from before. */
    fun toFields(): Map<String, String> {
        val structured = !givenName.isNullOrBlank() || !familyName.isNullOrBlank()
        val (first, last) = when {
            structured -> listOfNotNull(givenName, middleName).filter { it.isNotBlank() }.joinToString(" ") to familyName.orEmpty()
            // A company's own card: its name is the company, not a person's.
            displayName.isNullOrBlank() || displayName.trim() == company?.trim() -> "" to ""
            else -> splitName(displayName)
        }
        return mapOf(
            Field.FIRST_NAME to first.trim(),
            Field.LAST_NAME to last.trim(),
            Field.PHONE to best(phones).orEmpty(),
            Field.EMAIL to best(emails).orEmpty(),
            Field.COMPANY to company.orEmpty().trim(),
            Field.JOB_TITLE to jobTitle.orEmpty().trim(),
            Field.ADDRESS to address.orEmpty().trim(),
            Field.WEBSITE to website.orEmpty().trim(),
            Field.NOTE to note.orEmpty().trim(),
        )
    }

    companion object {
        /** The number or address to use: the contact's main one, else a mobile number, else the first. */
        fun best(values: List<PickedValue>): String? =
            (values.firstOrNull { it.primary } ?: values.firstOrNull { it.mobile } ?: values.firstOrNull())?.value?.trim()

        /** "Dana Ben David" → "Dana Ben" and "David": the last word is the family name. */
        fun splitName(name: String): Pair<String, String> {
            val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when (words.size) {
                0 -> "" to ""
                1 -> words[0] to ""
                else -> words.dropLast(1).joinToString(" ") to words.last()
            }
        }
    }
}
