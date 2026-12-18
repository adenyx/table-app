package com.avramenko.tableapp.ui

import com.avramenko.tableapp.ui.input.InputViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val uiModule = module {
    viewModelOf(::InputViewModel)
}
