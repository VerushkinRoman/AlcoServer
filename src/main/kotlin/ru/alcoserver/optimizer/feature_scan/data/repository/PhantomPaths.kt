package ru.alcoserver.optimizer.feature_scan.data.repository

/**
 * Фантомный путь — это путь, в котором повторяется префикс документа:
 * `users/{uid}/users/{uid}/settings`. Такой путь появился из-за повторной
 * склейки полного пути подколлекции с путём родительского документа.
 */
internal fun isPhantomPath(path: String): Boolean {
    val segments = path.split('/')
    // Повторяется путь документа, а он всегда состоит из чётного числа сегментов.
    for (size in 2..segments.size / 2 step 2) {
        if (segments.subList(0, size) == segments.subList(size, size * 2)) return true
    }
    return false
}
