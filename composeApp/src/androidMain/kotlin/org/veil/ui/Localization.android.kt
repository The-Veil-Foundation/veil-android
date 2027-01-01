package org.veil.ui

import org.veil.core.AppLanguage
import java.util.Locale

actual fun systemLanguage(): AppLanguage =
    AppLanguage.fromCode(Locale.getDefault().language)
