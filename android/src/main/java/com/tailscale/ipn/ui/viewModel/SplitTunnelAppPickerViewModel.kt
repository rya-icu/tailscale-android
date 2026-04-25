// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tailscale.ipn.App
import com.tailscale.ipn.mdm.MDMSettings
import com.tailscale.ipn.mdm.SettingState
import com.tailscale.ipn.ui.util.InstalledApp
import com.tailscale.ipn.ui.util.InstalledAppsManager
import com.tailscale.ipn.ui.util.set
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine

class SplitTunnelAppPickerViewModel : ViewModel() {
    val installedAppsManager = InstalledAppsManager(packageManager = App.get().packageManager)

    val installedApps: StateFlow<List<InstalledApp>> =
        flow {
            emit(installedAppsManager.fetchInstalledApps())
            initSelectedPackageNames()
        }
            .flowOn(Dispatchers.IO)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = listOf(),
            )
    val selectedPackageNames: StateFlow<List<String>> = MutableStateFlow(listOf())

    val allowSelected: StateFlow<Boolean> = MutableStateFlow(App.get().allowSelectedPackages())
    val showHeaderMenu: StateFlow<Boolean> = MutableStateFlow(false)
    val showSwitchDialog: StateFlow<Boolean> = MutableStateFlow(false)

    val mdmExcludedPackages: StateFlow<SettingState<String?>> = MDMSettings.excludedPackages.flow
    val mdmIncludedPackages: StateFlow<SettingState<String?>> = MDMSettings.includedPackages.flow

    val searchQuery: StateFlow<String> = MutableStateFlow("")

    val filteredApps: StateFlow<List<InstalledApp>> =
        combine(installedApps, searchQuery) { apps, query ->
            if (query.isEmpty()) {
                apps
            } else {
                apps.filter { app ->
                    app.name.contains(query, ignoreCase = true) ||
                            app.packageName.contains(query, ignoreCase = true)
                }
            }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = listOf(),
            )

    private var saveJob: Job? = null

    private fun initSelectedPackageNames() {
        allowSelected.set(App.get().allowSelectedPackages())
        selectedPackageNames.set(
            App.get()
                .selectedPackageNames()
                .let {
                    if (!allowSelected.value) {
                        it.union(App.get().builtInDisallowedPackageNames)
                    } else {
                        it
                    }
                }
                .intersect(installedApps.value.map { it.packageName }.toSet())
                .toList()
        )
    }

    private fun initSelectedPackageNamesWithDefault() {
        allowSelected.set(App.get().allowSelectedPackages())
        selectedPackageNames.set(
            App.get()
                .builtInDisallowedPackageNames
                .let {
                    if (allowSelected.value) {
                        emptyList()
                    } else
                        it
                }
                .intersect(installedApps.value.map { it.packageName }.toSet())
                .toList()
        )

    }

    fun performSelectionSwitch() {
        App.get().switchUserSelectedPackages()
        initSelectedPackageNames()
    }

    fun select(packageName: String) {
        if (selectedPackageNames.value.contains(packageName)) return

        selectedPackageNames.set(selectedPackageNames.value + packageName)
        debounceSave()
    }

    fun deselect(packageName: String) {
        selectedPackageNames.set(selectedPackageNames.value - packageName)
        debounceSave()
    }


    // 添加新方法
    fun updateSearchQuery(query: String) {
        searchQuery.set(query)
    }

    fun selectAll() {
        val filterPackageNames = filteredApps.value.map { it.packageName }
            .filter { !App.get().builtInDisallowedPackageNames.contains(it) }
        selectedPackageNames.set((selectedPackageNames.value + filterPackageNames).distinct())
        debounceSave()
    }

    fun deselectAll() {
        val filterPackageNames = filteredApps.value.map { it.packageName }
            .filter { !App.get().builtInDisallowedPackageNames.contains(it) }
        selectedPackageNames.set((selectedPackageNames.value - filterPackageNames.toSet()).distinct())
        debounceSave()
    }

    private fun debounceSave() {
        saveJob?.cancel()
        saveJob =
            viewModelScope.launch {
                delay(500) // Wait to batch multiple rapid updates
                App.get().updateUserSelectedPackages(selectedPackageNames.value)
            }
    }
}
