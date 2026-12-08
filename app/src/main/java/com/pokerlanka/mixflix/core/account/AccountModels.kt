package com.pokerlanka.mixflix.core.account

/** A household account holds at most this many profiles. Guest is not one of them. */
const val MAX_PROFILES = 5

/** Profile PINs and the account PIN are this many digits. */
const val PIN_LENGTH = 4

const val MAX_NAME_LENGTH = 24

/**
 * The lists of whoever uses the app without choosing a profile. Guest is where the app starts,
 * and where everything saved before profiles existed went. It has no row in the profiles table.
 */
const val GUEST_PROFILE_ID = "guest"

/** Who is using the app right now. */
sealed interface ActiveSession {
    /** The id the lists are saved under. */
    val listId: String

    data class Member(val profileId: String) : ActiveSession {
        override val listId: String get() = profileId
    }

    /** The default: anyone, without choosing a profile. */
    data object Guest : ActiveSession {
        override val listId: String get() = GUEST_PROFILE_ID
    }
}

/** The answer to a PIN check. */
sealed interface SecretCheck {
    data object Ok : SecretCheck
    data object Wrong : SecretCheck
    data class Locked(val seconds: Int) : SecretCheck
}

/** A trimmed name, cut to [MAX_NAME_LENGTH]. */
fun cleanName(raw: String): String = raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME_LENGTH)

fun isValidPin(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }
