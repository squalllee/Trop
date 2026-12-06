//
//  SettingsView.swift
//  Trop
//
//  Created by 686udjie on 16/07/2026.
//

import SwiftUI

struct SettingsView: View {
    @Environment(SettingsStore.self) private var settings
    @Bindable private var account = AccountSheetState.shared

    var body: some View {
        List {
            Section {
                if account.isLoggedIn {
                    Label(account.accountName, systemImage: "person.crop.circle.badge.checkmark")
                    Button("Sign out of Google") { Task { await account.signOut() } }
                } else {
                    Label("Anonymous playback", systemImage: "person.crop.circle")
                    Button("Sign in to Google") {
                        account.errorMessage = nil
                        account.isLoginSheetPresented = true
                    }
                    .disabled(account.isSigningIn)
                    if account.rememberSession {
                        Button("Remove saved sign-in") { Task { await account.signOut() } }
                    }
                }
                Text("Playlists and likes are stored locally.")
                    .font(.caption).foregroundStyle(.secondary)
                if let error = account.errorMessage {
                    Text(error).font(.caption).foregroundStyle(.red)
                }
            } header: {
                Text("Google account")
            }

            Section {
                SettingsNavigationRow("Appearance", icon: "paintpalette") {
                    AppearanceSettingsView()
                }
            } header: {
                Text("Appearance")
            }

            Section {
                SettingsNavigationRow("Player", icon: "play.circle") {
                    PlayerSettingsView()
                }
                SettingsNavigationRow("Downloads", icon: "arrow.down.circle") {
                    DownloadSettingsView()
                }
            } header: {
                Text("Playback & Offline")
            }

            Section {
                SettingsNavigationRow("Content", icon: "globe") {
                    ContentSettingsView()
                }
            } header: {
                Text("Content")
            }

            Section {
                SettingsNavigationRow("About", icon: "info.circle") {
                    AboutSettingsView()
                }
            } header: {
                Text("About")
            }
        }
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.inline)
        .miniPlayerTracksScroll()
        .task { await account.restoreIfNeeded() }
        .sheet(isPresented: $account.isLoginSheetPresented, onDismiss: account.cancelSignIn) {
            GoogleSignInView(account: account)
        }
    }

}
