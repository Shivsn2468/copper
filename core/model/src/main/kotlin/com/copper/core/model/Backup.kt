package com.copper.core.model

/** Why a backup file can't be used. In every case the data in Copper stays as it is. */
enum class BackupProblem {
    /** Some other kind of file. */
    NOT_A_BACKUP,

    /** Part of the file is missing or changed. */
    DAMAGED,

    WRONG_PASSWORD,

    /** Made by a newer Copper than this one. */
    NEWER,
}

class BackupException(val problem: BackupProblem, cause: Throwable? = null) : Exception(problem.name, cause)
