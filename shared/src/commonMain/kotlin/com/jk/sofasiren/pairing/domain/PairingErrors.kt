package com.jk.sofasiren.pairing.domain

/** The service no longer knows this Device, so its saved identity is useless and has been removed. */
class DeviceForgottenException : Exception("This device is no longer registered")

/** The service could not be reached (no network, timeout, ...). */
class ServerUnreachableException(cause: Throwable) : Exception("Couldn't reach the server", cause)

/** The Pairing Code was rejected: wrong, expired or already used. */
class InvalidPairingCodeException : Exception("Pairing code is not valid or has expired")

/** The Worker refused or could not hand over a Signal. The message is safe to show the user. */
class SignalNotSentException(message: String) : Exception(message)
