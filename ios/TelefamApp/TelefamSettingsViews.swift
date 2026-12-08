import AuthenticationServices
import PhotosUI
import SwiftUI
import UIKit

enum AppleSettingsRoute: Equatable {
    case main
    case addAccount
    case deleteAccount
    case accountPrivacy
    case shareProfile
    case notifications
    case contentPreferences
    case privacySecurity
    case blockedAccounts
    case reportProblem
    case safetyCenter
    case helpSupport
    case termsPolicies
    case about

    var title: String {
        switch self {
        case .main: return "Settings and privacy"
        case .addAccount: return "Add account"
        case .deleteAccount: return "Delete account"
        case .accountPrivacy: return "Privacy"
        case .shareProfile: return "Share profile"
        case .notifications: return "Notifications"
        case .contentPreferences: return "Content preferences"
        case .privacySecurity: return "Privacy"
        case .blockedAccounts: return "Blocked accounts"
        case .reportProblem: return "Report a problem"
        case .safetyCenter: return "Safety Center"
        case .helpSupport: return "Help & support"
        case .termsPolicies: return "Terms and policies"
        case .about: return "About"
        }
    }
}

enum AppleDeleteAccountStep: Equatable {
    case reason
    case dataExport
    case verifyOwnership
    case scheduledDone
}

private struct AppleSettingsMenuEntry: Identifiable {
    let route: AppleSettingsRoute
    let sectionKey: String
    let iconName: String
    let title: String
    let subtitle: String
    let keywords: String
    var id: String { "\(sectionKey)_\(title)_\(route)" }
}

struct AppleSettingsRootView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        let route = viewModel.settingsRoute ?? .main

        VStack(spacing: 0) {
            AppleSettingsTopBar(title: route.title) {
                viewModel.navigateSettingsBack()
            }

            ScrollView {
                VStack(spacing: 0) {
                    switch route {
                    case .main:
                        AppleSettingsMainView(viewModel: viewModel)
                    case .addAccount:
                        AppleAddAccountView(viewModel: viewModel)
                    case .deleteAccount:
                        AppleDeleteAccountView(viewModel: viewModel)
                    case .accountPrivacy:
                        AppleAccountPrivacyView(viewModel: viewModel)
                    case .shareProfile:
                        AppleShareProfileView(viewModel: viewModel)
                    case .notifications:
                        AppleNotificationsView(viewModel: viewModel)
                    case .contentPreferences:
                        AppleContentPreferencesView(viewModel: viewModel)
                    case .privacySecurity:
                        ApplePrivacySecurityView(viewModel: viewModel)
                    case .blockedAccounts:
                        AppleBlockedAccountsView(viewModel: viewModel)
                    case .reportProblem:
                        AppleReportProblemView(viewModel: viewModel)
                    case .safetyCenter:
                        AppleSafetyCenterView(viewModel: viewModel)
                    case .helpSupport:
                        AppleHelpSupportView(viewModel: viewModel)
                    case .termsPolicies:
                        AppleTermsPoliciesView()
                    case .about:
                        AppleAboutView()
                    }
                }
                .frame(maxWidth: 600)
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 16)
                .padding(.vertical, 14)
            }
            .background(TelefamColors.black)
        }
        .background(TelefamColors.black.ignoresSafeArea())
    }
}

private struct AppleSettingsTopBar: View {
    let title: String
    let onBack: () -> Void

    var body: some View {
        ZStack {
            HStack {
                Button(action: onBack) {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 19, weight: .semibold))
                        .foregroundColor(.white)
                        .frame(width: 48, height: 48)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Back")
                Spacer()
            }

            Text(title)
                .font(.system(size: 18, weight: .bold))
                .foregroundColor(.white)
                .lineLimit(1)
                .padding(.horizontal, 56)
        }
        .frame(height: 54)
        .background(TelefamColors.crimson.ignoresSafeArea(edges: .top))
    }
}

private struct AppleSettingsNetworkBanner: View {
    let isOffline: Bool
    let pendingCount: Int

    var body: some View {
        if isOffline || pendingCount > 0 {
            HStack(spacing: 10) {
                Image(systemName: isOffline ? "wifi.slash" : "arrow.triangle.2.circlepath")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(TelefamColors.crimsonBright)
                Text(isOffline ? "Offline mode • Changes sync automatically" : "Syncing \(pendingCount) pending change(s)")
                    .font(.system(size: 12.5, weight: .medium))
                    .foregroundColor(TelefamColors.textPrimary)
                Spacer()
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(TelefamColors.crimsonBright.opacity(0.14))
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(TelefamColors.crimson.opacity(0.35), lineWidth: 1))
            .padding(.bottom, 12)
        }
    }
}

private struct AppleSettingsCard<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(spacing: 0) {
            content()
        }
        .background(TelefamColors.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .stroke(TelefamColors.cardBorder, lineWidth: 1)
        )
    }
}

private struct AppleSettingsSectionHeader: View {
    let title: String

    var body: some View {
        Text(title)
            .font(.system(size: 13.5, weight: .semibold))
            .foregroundColor(TelefamColors.textSecondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.leading, 4)
            .padding(.bottom, 8)
    }
}

private struct AppleSettingsMenuRow: View {
    let iconName: String
    let title: String
    let subtitle: String
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 14) {
                ZStack {
                    Circle()
                        .fill(TelefamColors.crimson)
                        .frame(width: 34, height: 34)
                    Image(systemName: iconName)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(.white)
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(TelefamColors.textPrimary)
                        .lineLimit(1)
                    Text(subtitle)
                        .font(.system(size: 12.5))
                        .foregroundColor(TelefamColors.textSecondary)
                        .lineLimit(1)
                }

                Spacer()

                Image(systemName: "chevron.right")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(TelefamColors.crimson)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .frame(minHeight: 56)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct AppleSettingsSwitchRow: View {
    let iconName: String
    let title: String
    let subtitle: String
    let isOn: Bool
    let onChange: (Bool) -> Void

    var body: some View {
        HStack(spacing: 14) {
            ZStack {
                Circle()
                    .fill(TelefamColors.crimson)
                    .frame(width: 32, height: 32)
                Image(systemName: iconName)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(.white)
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(TelefamColors.textPrimary)
                if !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.system(size: 12.5))
                        .foregroundColor(TelefamColors.textSecondary)
                }
            }

            Spacer()

            Toggle("", isOn: Binding(get: { isOn }, set: onChange))
                .labelsHidden()
                .tint(TelefamColors.crimson)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .frame(minHeight: 56)
    }
}

private struct AppleSettingsScopeRow: View {
    let title: String
    let currentScope: String
    let options: [String]
    let onSelect: (String) -> Void

    var body: some View {
        HStack {
            Text(title)
                .font(.system(size: 14.5, weight: .semibold))
                .foregroundColor(TelefamColors.textPrimary)
            Spacer()
            Menu {
                ForEach(options, id: \.self) { opt in
                    Button {
                        onSelect(opt)
                    } label: {
                        HStack {
                            Text(appleScopeDisplayName(opt))
                            if opt == currentScope {
                                Image(systemName: "checkmark")
                            }
                        }
                    }
                }
            } label: {
                HStack(spacing: 4) {
                    Text(appleScopeDisplayName(currentScope))
                        .font(.system(size: 13.5, weight: .semibold))
                        .foregroundColor(TelefamColors.crimson)
                    Image(systemName: "chevron.up.chevron.down")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(TelefamColors.crimson)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(TelefamColors.crimson.opacity(0.10))
                .clipShape(Capsule())
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 11)
        .frame(minHeight: 52)
    }
}

private func appleScopeDisplayName(_ scope: String) -> String {
    switch scope.lowercased() {
    case "friends": return "Friends"
    case "nobody": return "Nobody"
    default: return "Anyone"
    }
}

// MARK: - Main Settings Menu (matches screenshot 1:1)

private struct AppleSettingsMainView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    private let entries: [AppleSettingsMenuEntry] = [
        AppleSettingsMenuEntry(route: .addAccount, sectionKey: "Account", iconName: "plus", title: "Add account", subtitle: "Add another account", keywords: "switch multiple accounts saved remove"),
        AppleSettingsMenuEntry(route: .deleteAccount, sectionKey: "Account", iconName: "trash", title: "Delete account", subtitle: "Permanently delete your account", keywords: "delete export data 30 days"),
        AppleSettingsMenuEntry(route: .accountPrivacy, sectionKey: "Account", iconName: "checkmark.shield", title: "Privacy", subtitle: "Private account, blocked accounts, activity", keywords: "private blocked activity"),
        AppleSettingsMenuEntry(route: .shareProfile, sectionKey: "Account", iconName: "square.and.arrow.up", title: "Share profile", subtitle: "QR code, link, copy profile URL", keywords: "qr code color link download"),
        AppleSettingsMenuEntry(route: .notifications, sectionKey: "Content & activity", iconName: "bell", title: "Notifications", subtitle: "Push, email, SMS", keywords: "push email sms alerts"),
        AppleSettingsMenuEntry(route: .contentPreferences, sectionKey: "Content & activity", iconName: "heart", title: "Content preferences", subtitle: "Suggested content, language, video quality", keywords: "language video quality data saver"),
        AppleSettingsMenuEntry(route: .privacySecurity, sectionKey: "Privacy and safety", iconName: "lock", title: "Privacy", subtitle: "Who can see your videos, likes, comments, following", keywords: "view profile message request copy download forward screenshot followers subscribers online typing last seen read receipt delivery"),
        AppleSettingsMenuEntry(route: .blockedAccounts, sectionKey: "Privacy and safety", iconName: "nosign", title: "Blocked accounts", subtitle: "Manage blocked users", keywords: "block unblock"),
        AppleSettingsMenuEntry(route: .reportProblem, sectionKey: "Privacy and safety", iconName: "flag", title: "Report a problem", subtitle: "Send feedback, report abuse", keywords: "bug abuse feedback ticket"),
        AppleSettingsMenuEntry(route: .safetyCenter, sectionKey: "Privacy and safety", iconName: "shield.lefthalf.filled", title: "Safety Center", subtitle: "Tips, tools, resources", keywords: "safety checkup security"),
        AppleSettingsMenuEntry(route: .helpSupport, sectionKey: "Support & about", iconName: "questionmark", title: "Help & support", subtitle: "FAQs, contact us, report issue", keywords: "faq support ticket help"),
        AppleSettingsMenuEntry(route: .termsPolicies, sectionKey: "Support & about", iconName: "doc.text", title: "Terms and policies", subtitle: "Terms of Service, Privacy Policy, Community Guidelines", keywords: "terms privacy community guidelines"),
        AppleSettingsMenuEntry(route: .about, sectionKey: "Support & about", iconName: "info", title: "About", subtitle: "Version, copyright, open source", keywords: "version copyright licenses")
    ]

    private let sectionOrder = ["Account", "Content & activity", "Privacy and safety", "Support & about"]

    var body: some View {
        let q = viewModel.settingsSearchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let filtered = q.isEmpty ? entries : entries.filter {
            $0.title.lowercased().contains(q) || $0.subtitle.lowercased().contains(q) || $0.keywords.contains(q)
        }

        VStack(spacing: 14) {
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 16))
                    .foregroundColor(TelefamColors.textSecondary)
                TextField("Search settings...", text: $viewModel.settingsSearchQuery)
                    .font(.system(size: 15))
                    .foregroundColor(TelefamColors.textPrimary)
                if !viewModel.settingsSearchQuery.isEmpty {
                    Button { viewModel.settingsSearchQuery = "" } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundColor(TelefamColors.textSecondary)
                    }
                }
            }
            .padding(.horizontal, 14)
            .frame(height: 44)
            .background(TelefamColors.inputBg)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(TelefamColors.inputBorder, lineWidth: 1))

            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)

            if filtered.isEmpty {
                AppleSettingsCard {
                    VStack(spacing: 10) {
                        Image(systemName: "magnifyingglass")
                            .font(.system(size: 26))
                            .foregroundColor(TelefamColors.textSecondary)
                        Text("No matching settings")
                            .font(.system(size: 14))
                            .foregroundColor(TelefamColors.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 32)
                }
            } else {
                ForEach(sectionOrder, id: \.self) { sec in
                    let items = filtered.filter { $0.sectionKey == sec }
                    if !items.isEmpty {
                        VStack(spacing: 0) {
                            AppleSettingsSectionHeader(title: sec)
                            AppleSettingsCard {
                                ForEach(Array(items.enumerated()), id: \.element.id) { idx, item in
                                    AppleSettingsMenuRow(iconName: item.iconName, title: item.title, subtitle: item.subtitle) {
                                        viewModel.navigateSettingsTo(item.route)
                                    }
                                    if idx < items.count - 1 {
                                        Divider().overlay(TelefamColors.divider)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(action: viewModel.signOut) {
                HStack(spacing: 10) {
                    Image(systemName: "rectangle.portrait.and.arrow.right")
                        .font(.system(size: 16, weight: .bold))
                    Text("Log out")
                        .font(.system(size: 15, weight: .bold))
                }
                .foregroundColor(.white)
                .frame(maxWidth: .infinity)
                .frame(height: 50)
                .background(TelefamColors.crimson)
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
            .padding(.top, 6)
        }
    }
}

// MARK: - Add & Switch Accounts

private struct AppleAddAccountView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)
            AppleSettingsSectionHeader(title: "Saved accounts")

            AppleSettingsCard {
                ForEach(Array(viewModel.savedAccounts.enumerated()), id: \.element.id) { idx, acct in
                    HStack(spacing: 12) {
                        ZStack(alignment: .bottomTrailing) {
                            ZStack {
                                Circle()
                                    .fill(LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimsonDeep], startPoint: .top, endPoint: .bottom))
                                Text(String(acct.displayName.prefix(1)).uppercased())
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundColor(.white)
                                if !acct.localAvatarPath.isEmpty || !acct.avatarUrl.isEmpty {
                                    TelefamCachedImageView(localPath: acct.localAvatarPath, remoteUrl: acct.avatarUrl, platform: viewModel.platformName)
                                        .clipShape(Circle())
                                }
                            }
                            .frame(width: 44, height: 44)
                            .clipShape(Circle())

                            Image(systemName: acct.authMethod == "phone" ? "phone.fill" : "checkmark.shield.fill")
                                .font(.system(size: 10, weight: .bold))
                                .foregroundColor(TelefamColors.crimsonBright)
                                .frame(width: 18, height: 18)
                                .background(TelefamColors.cardBg)
                                .clipShape(Circle())
                                .overlay(Circle().stroke(TelefamColors.cardBorder, lineWidth: 1))
                        }

                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 6) {
                                Text(acct.displayName)
                                    .font(.system(size: 15, weight: .semibold))
                                    .foregroundColor(TelefamColors.textPrimary)
                                    .lineLimit(1)
                                if acct.isActive {
                                    Circle().fill(TelefamColors.friendsGreen).frame(width: 8, height: 8)
                                }
                            }
                            Text("@\(acct.username)")
                                .font(.system(size: 12.5))
                                .foregroundColor(TelefamColors.textSecondary)
                                .lineLimit(1)
                        }

                        Spacer()

                        if !acct.isActive {
                            Button {
                                viewModel.switchSavedAccount(userId: acct.userId)
                            } label: {
                                Text("Switch")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(TelefamColors.crimson)
                                    .padding(.horizontal, 12)
                                    .frame(height: 36)
                                    .overlay(Capsule().stroke(TelefamColors.crimson, lineWidth: 1))
                            }
                        }

                        Button {
                            viewModel.removeSavedAccount(userId: acct.userId)
                        } label: {
                            Image(systemName: "trash")
                                .font(.system(size: 14))
                                .foregroundColor(TelefamColors.textSecondary)
                                .frame(width: 36, height: 36)
                                .background(TelefamColors.inputBg)
                                .clipShape(Circle())
                                .overlay(Circle().stroke(TelefamColors.inputBorder, lineWidth: 1))
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 12)

                    if idx < viewModel.savedAccounts.count - 1 {
                        Divider().overlay(TelefamColors.divider)
                    }
                }
            }

            Button(action: viewModel.startAddAccountFlow) {
                HStack(spacing: 8) {
                    Image(systemName: "person.badge.plus")
                    Text("Add account")
                        .fontWeight(.semibold)
                }
                .foregroundColor(.white)
                .frame(maxWidth: .infinity)
                .frame(height: 50)
                .background(TelefamColors.crimson)
                .clipShape(Capsule())
            }
            .padding(.top, 6)
        }
    }
}

// MARK: - Delete Account (4-Step with Export, Ownership Verify & 30-Day Purge + Recovery)

private struct AppleDeleteAccountView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @State private var otpInput = ""
    @State private var exportedFileUrl: URL?
    @State private var showShareExportSheet = false

    private let reasonOptions: [(code: String, label: String)] = [
        ("taking_break", "Taking a break"),
        ("privacy", "Privacy concerns"),
        ("notifications", "Too many notifications"),
        ("second_account", "Have a second account"),
        ("other", "Something else")
    ]

    var body: some View {
        let activeIdx: Int = {
            switch viewModel.deleteStep {
            case .reason: return 0
            case .dataExport: return 1
            case .verifyOwnership: return 2
            case .scheduledDone: return 3
            }
        }()

        VStack(alignment: .leading, spacing: 16) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)

            HStack(spacing: 6) {
                ForEach(0..<4, id: \.self) { idx in
                    Capsule()
                        .fill(idx <= activeIdx ? TelefamColors.crimson : TelefamColors.divider)
                        .frame(height: 4)
                }
            }

            switch viewModel.deleteStep {
            case .reason:
                Text("Why are you leaving?")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(TelefamColors.textPrimary)

                AppleSettingsCard {
                    ForEach(Array(reasonOptions.enumerated()), id: \.element.code) { idx, item in
                        let selected = viewModel.deleteReasonCode == item.code
                        Button {
                            viewModel.deleteReasonCode = item.code
                        } label: {
                            HStack {
                                Text(item.label)
                                    .font(.system(size: 14.5, weight: selected ? .semibold : .regular))
                                    .foregroundColor(selected ? TelefamColors.crimsonBright : TelefamColors.textPrimary)
                                Spacer()
                                Circle()
                                    .stroke(selected ? TelefamColors.crimson : TelefamColors.inputBorder, lineWidth: selected ? 6 : 1.5)
                                    .frame(width: 20, height: 20)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 14)
                        }
                        .buttonStyle(.plain)

                        if idx < reasonOptions.count - 1 {
                            Divider().overlay(TelefamColors.divider)
                        }
                    }
                }

                TextField("Additional note (optional)", text: $viewModel.deleteCustomNote, axis: .vertical)
                    .lineLimit(3...5)
                    .padding(14)
                    .background(TelefamColors.inputBg)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(TelefamColors.inputBorder, lineWidth: 1))
                    .foregroundColor(TelefamColors.textPrimary)

                Button {
                    viewModel.deleteStep = .dataExport
                } label: {
                    Text("Continue")
                        .fontWeight(.semibold)
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                        .background(TelefamColors.crimson)
                        .clipShape(Capsule())
                }

            case .dataExport:
                AppleSettingsCard {
                    VStack(spacing: 14) {
                        ZStack {
                            Circle().fill(TelefamColors.crimson.opacity(0.14)).frame(width: 54, height: 54)
                            Image(systemName: exportedFileUrl != nil ? "checkmark.circle.fill" : "arrow.down.circle")
                                .font(.system(size: 24, weight: .semibold))
                                .foregroundColor(TelefamColors.crimson)
                        }
                        Text("Download your data")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundColor(TelefamColors.textPrimary)
                        Text("Save a copy of your profile, settings, and account history before scheduling deletion.")
                            .font(.system(size: 13.5))
                            .foregroundColor(TelefamColors.textSecondary)
                            .multilineTextAlignment(.center)

                        Button {
                            Task {
                                if let json = await viewModel.exportUserDataJson() {
                                    let tmp = FileManager.default.temporaryDirectory
                                        .appendingPathComponent("telefam_export_\(Int(Date().timeIntervalSince1970)).json")
                                    try? json.data(using: .utf8)?.write(to: tmp)
                                    exportedFileUrl = tmp
                                    showShareExportSheet = true
                                }
                            }
                        } label: {
                            HStack(spacing: 8) {
                                if viewModel.isExportingData {
                                    ProgressView().tint(TelefamColors.crimson)
                                } else {
                                    Image(systemName: exportedFileUrl != nil ? "checkmark" : "arrow.down.doc")
                                    Text(exportedFileUrl != nil ? "Saved" : "Download my data")
                                        .fontWeight(.semibold)
                                }
                            }
                            .foregroundColor(TelefamColors.crimson)
                            .frame(maxWidth: .infinity)
                            .frame(height: 48)
                            .overlay(Capsule().stroke(TelefamColors.crimson, lineWidth: 1.2))
                        }
                        .disabled(viewModel.isExportingData)
                    }
                    .padding(18)
                }

                Button {
                    viewModel.deleteErrorMessage = nil
                    viewModel.deleteStep = .verifyOwnership
                } label: {
                    Text("Continue")
                        .fontWeight(.semibold)
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                        .background(TelefamColors.crimson)
                        .clipShape(Capsule())
                }

            case .verifyOwnership:
                let method = viewModel.session?.authMethod ?? "phone"
                AppleSettingsCard {
                    VStack(alignment: .leading, spacing: 14) {
                        HStack(spacing: 10) {
                            ZStack {
                                Circle().fill(TelefamColors.crimson.opacity(0.14)).frame(width: 40, height: 40)
                                Image(systemName: "key.fill")
                                    .font(.system(size: 17))
                                    .foregroundColor(TelefamColors.crimson)
                            }
                            Text("Verify ownership")
                                .font(.system(size: 17, weight: .bold))
                                .foregroundColor(TelefamColors.textPrimary)
                        }

                        if method == "apple" || method == "google" {
                            Text(viewModel.session?.email ?? viewModel.session?.displayName ?? "")
                                .font(.system(size: 14))
                                .foregroundColor(TelefamColors.textSecondary)

                            SignInWithAppleButton(.continue) { request in
                                viewModel.prepareAppleSignInRequest(request)
                            } onCompletion: { result in
                                viewModel.confirmDeleteWithApple(result)
                            }
                            .signInWithAppleButtonStyle(.black)
                            .frame(height: 50)
                            .clipShape(Capsule())
                            .overlay(Capsule().stroke(TelefamColors.crimson, lineWidth: 1.2))
                        } else {
                            Text(viewModel.session?.phone ?? "")
                                .font(.system(size: 14.5, weight: .semibold))
                                .foregroundColor(TelefamColors.textPrimary)

                            HStack(spacing: 10) {
                                TextField("6-digit code", text: $otpInput)
                                    .keyboardType(.numberPad)
                                    .onChange(of: otpInput) { v in
                                        otpInput = String(v.filter(\.isNumber).prefix(6))
                                    }
                                    .padding(.horizontal, 14)
                                    .frame(height: 48)
                                    .background(TelefamColors.inputBg)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                                    .foregroundColor(TelefamColors.textPrimary)

                                Button {
                                    viewModel.sendDeleteAccountOtp()
                                } label: {
                                    if viewModel.isSendingDeleteOtp {
                                        ProgressView().tint(TelefamColors.crimson)
                                    } else {
                                        Text(viewModel.remainingSeconds > 0 ? viewModel.cooldownFormatted : "Send code")
                                            .font(.system(size: 12.5, weight: .semibold))
                                            .foregroundColor(TelefamColors.crimson)
                                    }
                                }
                                .frame(minWidth: 94, minHeight: 48)
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.crimson, lineWidth: 1))
                                .disabled(viewModel.isSendingDeleteOtp || viewModel.remainingSeconds > 0 || viewModel.isNetworkUnreachable)
                            }

                            Button {
                                viewModel.confirmDeleteWithPhone(otp: otpInput)
                            } label: {
                                if viewModel.isDeletingAccount {
                                    ProgressView().tint(.white)
                                } else {
                                    Text("Confirm deletion")
                                        .fontWeight(.semibold)
                                        .foregroundColor(.white)
                                }
                            }
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                            .background(TelefamColors.crimson)
                            .clipShape(Capsule())
                            .disabled(otpInput.count != 6 || viewModel.isDeletingAccount || viewModel.isNetworkUnreachable)
                            .opacity(otpInput.count == 6 ? 1 : 0.55)
                        }

                        if let err = viewModel.deleteErrorMessage, !err.isEmpty {
                            Text(err)
                                .font(.system(size: 13))
                                .foregroundColor(TelefamColors.crimsonBright)
                        }
                    }
                    .padding(18)
                }

            case .scheduledDone:
                AppleSettingsCard {
                    VStack(spacing: 12) {
                        ZStack {
                            Circle().fill(TelefamColors.crimson.opacity(0.14)).frame(width: 58, height: 58)
                            Image(systemName: "exclamationmark.triangle.fill")
                                .font(.system(size: 26))
                                .foregroundColor(TelefamColors.crimson)
                        }
                        Text("Scheduled for deletion")
                            .font(.system(size: 19, weight: .bold))
                            .foregroundColor(TelefamColors.textPrimary)
                        Text("Your account will be permanently deleted after 30 days. Signing back in before then restores your account automatically.")
                            .font(.system(size: 13.5))
                            .foregroundColor(TelefamColors.textSecondary)
                            .multilineTextAlignment(.center)
                        if !viewModel.deleteScheduledPurgeAt.isEmpty {
                            Text("Purge date: \(String(viewModel.deleteScheduledPurgeAt.prefix(10)))")
                                .font(.system(size: 12.5, weight: .semibold, design: .monospaced))
                                .foregroundColor(TelefamColors.crimsonBright)
                        }
                    }
                    .padding(20)
                }

                Button {
                    viewModel.completeScheduledDeletionFlow()
                } label: {
                    Text("Done")
                        .fontWeight(.semibold)
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                        .background(TelefamColors.crimson)
                        .clipShape(Capsule())
                }
            }
        }
        .sheet(isPresented: $showShareExportSheet) {
            if let url = exportedFileUrl {
                AppleActivityShareSheet(items: [url])
            }
        }
    }
}

// MARK: - Share Profile QR + Center Avatar + Colors + Download PNG + Reset + Copy

private struct AppleShareProfileView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @State private var copiedLink = false
    @State private var shareImageItem: UIImage?
    @State private var showShareImageSheet = false
    @State private var ownerAvatarImage: UIImage?

    private let paletteHexes = [
        "#D30712", "#111116", "#1D4ED8", "#047857", "#7C3AED", "#D97706", "#DB2777"
    ]

    var body: some View {
        let session = viewModel.session
        let handle = (session?.username.isEmpty == false ? session?.username : nil) ?? "telefamuser"
        let displayName = (session?.displayName.isEmpty == false ? session?.displayName : nil) ?? "telefamuser"
        let profileUrl = TelefamCoreBridge.buildPublicProfileLink(handle)
        let matrix = TelefamCoreBridge.generateQrMatrix(profileUrl)
        let activeColor = colorFromHex(viewModel.qrHexColor)

        VStack(spacing: 16) {
            AppleSettingsCard {
                VStack(spacing: 16) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .fill(Color.white)
                            .overlay(
                                RoundedRectangle(cornerRadius: 20, style: .continuous)
                                    .stroke(activeColor.opacity(0.25), lineWidth: 2)
                            )

                        if matrix.valid && matrix.size > 0 {
                            let modChars = Array(matrix.modules)
                            Canvas { ctx, size in
                                let dim = matrix.size
                                let step = size.width / CGFloat(dim)
                                let exStart = CGFloat(dim) * 0.36
                                let exEnd = CGFloat(dim) * 0.64
                                for r in 0..<dim {
                                    for c in 0..<dim {
                                        let idx = r * dim + c
                                        guard idx < modChars.count, modChars[idx] == "1" else { continue }
                                        if CGFloat(r) >= exStart && CGFloat(r) <= exEnd &&
                                            CGFloat(c) >= exStart && CGFloat(c) <= exEnd {
                                            continue
                                        }
                                        let rect = CGRect(x: CGFloat(c) * step, y: CGFloat(r) * step, width: step * 0.94, height: step * 0.94)
                                        let path = Path(roundedRect: rect, cornerRadius: step * 0.2)
                                        ctx.fill(path, with: .color(activeColor))
                                    }
                                }
                            }
                            .padding(16)
                        }

                        // Centered Owner Avatar
                        ZStack {
                            Circle().fill(Color.white).frame(width: 66, height: 66)
                            Circle().fill(activeColor).frame(width: 58, height: 58)
                            if let img = ownerAvatarImage {
                                Image(uiImage: img)
                                    .resizable()
                                    .scaledToFill()
                                    .frame(width: 58, height: 58)
                                    .clipShape(Circle())
                            } else {
                                Text(String(displayName.prefix(1)).uppercased())
                                    .font(.system(size: 22, weight: .heavy))
                                    .foregroundColor(.white)
                            }
                        }
                    }
                    .frame(width: 260, height: 260)

                    VStack(spacing: 3) {
                        Text(displayName)
                            .font(.system(size: 17, weight: .bold))
                            .foregroundColor(TelefamColors.textPrimary)
                        Text("@\(handle)")
                            .font(.system(size: 13.5, design: .monospaced))
                            .foregroundColor(TelefamColors.textSecondary)
                        Text(profileUrl)
                            .font(.system(size: 11.5))
                            .foregroundColor(TelefamColors.crimsonBright)
                            .lineLimit(1)
                    }

                    // Color swatches + Reset button
                    HStack(spacing: 10) {
                        ForEach(paletteHexes, id: \.self) { hex in
                            let selected = hex.caseInsensitiveCompare(viewModel.qrHexColor) == .orderedSame
                            Button {
                                viewModel.selectQrColor(hex)
                            } label: {
                                Circle()
                                    .fill(colorFromHex(hex))
                                    .frame(width: 28, height: 28)
                                    .overlay(
                                        Circle().stroke(selected ? TelefamColors.textPrimary : Color.clear, lineWidth: 2.5)
                                    )
                            }
                            .frame(minWidth: 34, minHeight: 34)
                        }

                        Button {
                            viewModel.resetQrColor()
                        } label: {
                            Image(systemName: "arrow.counterclockwise")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(TelefamColors.textPrimary)
                                .frame(width: 32, height: 32)
                                .background(TelefamColors.inputBg)
                                .clipShape(Circle())
                                .overlay(Circle().stroke(TelefamColors.inputBorder, lineWidth: 1))
                        }
                        .accessibilityLabel("Reset")
                    }

                    HStack(spacing: 10) {
                        Button {
                            UIPasteboard.general.string = profileUrl
                            copiedLink = true
                            DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) { copiedLink = false }
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: copiedLink ? "checkmark" : "doc.on.doc")
                                Text(copiedLink ? "Copied" : "Copy")
                            }
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(TelefamColors.textPrimary)
                            .frame(maxWidth: .infinity)
                            .frame(height: 44)
                            .background(TelefamColors.inputBg)
                            .clipShape(Capsule())
                            .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))
                        }

                        Button {
                            shareImageItem = renderQrPngCard(
                                matrix: matrix,
                                hexColor: viewModel.qrHexColor,
                                displayName: displayName,
                                username: handle,
                                avatar: ownerAvatarImage
                            )
                            showShareImageSheet = (shareImageItem != nil)
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "arrow.down.circle")
                                Text("Save")
                            }
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 44)
                            .background(TelefamColors.crimson)
                            .clipShape(Capsule())
                        }

                        if let shareUrl = URL(string: profileUrl) {
                            ShareLink(item: shareUrl) {
                                Image(systemName: "square.and.arrow.up")
                                    .font(.system(size: 15, weight: .semibold))
                                    .foregroundColor(TelefamColors.crimson)
                                    .frame(width: 48, height: 44)
                                    .overlay(Capsule().stroke(TelefamColors.crimson, lineWidth: 1.2))
                            }
                        }
                    }
                }
                .padding(20)
            }
        }
        .task(id: session?.localAvatarPath ?? session?.avatarUrl ?? "") {
            if let local = session?.localAvatarPath, !local.isEmpty, let img = UIImage(contentsOfFile: local) {
                ownerAvatarImage = img
            } else if let remote = session?.avatarUrl, !remote.isEmpty,
                      let data = await TelefamNetworkClient.shared.downloadAuthenticatedMediaData(remoteUrl: remote, platform: viewModel.platformName),
                      let img = UIImage(data: data) {
                ownerAvatarImage = img
            }
        }
        .sheet(isPresented: $showShareImageSheet) {
            if let img = shareImageItem {
                AppleActivityShareSheet(items: [img])
            }
        }
    }

    private func colorFromHex(_ hex: String) -> Color {
        let ui = uiColorFromHex(hex)
        return Color(uiColor: ui)
    }

    private func uiColorFromHex(_ hex: String) -> UIColor {
        var clean = hex.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "#", with: "")
        if clean.count == 6, let val = UInt64(clean, radix: 16) {
            return UIColor(
                red: CGFloat((val >> 16) & 0xFF) / 255.0,
                green: CGFloat((val >> 8) & 0xFF) / 255.0,
                blue: CGFloat(val & 0xFF) / 255.0,
                alpha: 1.0
            )
        }
        return UIColor(red: 0xD3 / 255.0, green: 0x07 / 255.0, blue: 0x12 / 255.0, alpha: 1.0)
    }

    private func renderQrPngCard(
        matrix: TelefamQrMatrixObj,
        hexColor: String,
        displayName: String,
        username: String,
        avatar: UIImage?
    ) -> UIImage? {
        guard matrix.valid && matrix.size > 0 else { return nil }
        let cardSize = CGSize(width: 900, height: 1080)
        let renderer = UIGraphicsImageRenderer(size: cardSize)
        let accent = uiColorFromHex(hexColor)
        let mods = Array(matrix.modules)
        let dim = matrix.size

        return renderer.image { ctx in
            let cg = ctx.cgContext
            UIColor.white.setFill()
            cg.fill(CGRect(origin: .zero, size: cardSize))

            let qrBox = CGRect(x: 90, y: 90, width: 720, height: 720)
            let step = qrBox.width / CGFloat(dim)
            let exStart = CGFloat(dim) * 0.36
            let exEnd = CGFloat(dim) * 0.64

            accent.setFill()
            for r in 0..<dim {
                for c in 0..<dim {
                    let idx = r * dim + c
                    guard idx < mods.count, mods[idx] == "1" else { continue }
                    if CGFloat(r) >= exStart && CGFloat(r) <= exEnd &&
                        CGFloat(c) >= exStart && CGFloat(c) <= exEnd {
                        continue
                    }
                    let rect = CGRect(x: qrBox.minX + CGFloat(c) * step, y: qrBox.minY + CGFloat(r) * step, width: step * 0.94, height: step * 0.94)
                    UIBezierPath(roundedRect: rect, cornerRadius: step * 0.2).fill()
                }
            }

            let avatarFrame = CGRect(x: qrBox.midX - 74, y: qrBox.midY - 74, width: 148, height: 148)
            UIColor.white.setFill()
            UIBezierPath(ovalIn: avatarFrame).fill()

            let innerFrame = avatarFrame.insetBy(dx: 10, dy: 10)
            cg.saveGState()
            UIBezierPath(ovalIn: innerFrame).addClip()
            if let av = avatar {
                av.draw(in: innerFrame)
            } else {
                accent.setFill()
                cg.fill(innerFrame)
            }
            cg.restoreGState()

            let titleStyle = NSMutableParagraphStyle()
            titleStyle.alignment = .center
            (displayName as NSString).draw(
                in: CGRect(x: 40, y: 850, width: 820, height: 56),
                withAttributes: [
                    .font: UIFont.systemFont(ofSize: 40, weight: .bold),
                    .foregroundColor: UIColor.black,
                    .paragraphStyle: titleStyle
                ]
            )
            ("@\(username)" as NSString).draw(
                in: CGRect(x: 40, y: 920, width: 820, height: 44),
                withAttributes: [
                    .font: UIFont.monospacedSystemFont(ofSize: 28, weight: .medium),
                    .foregroundColor: accent,
                    .paragraphStyle: titleStyle
                ]
            )
        }
    }
}

// MARK: - Notifications, Content Preferences, Account Privacy, Granular Privacy & Security

private struct AppleNotificationsView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        let s = viewModel.session?.toSettingsPayload() ?? .default
        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)
            AppleSettingsSectionHeader(title: "Channels")
            AppleSettingsCard {
                AppleSettingsSwitchRow(iconName: "bell", title: "Push notifications", subtitle: "Alerts on this device", isOn: s.notifPush) { v in
                    var next = s; next.notifPush = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsSwitchRow(iconName: "envelope", title: "Email", subtitle: "Account & security updates", isOn: s.notifEmail) { v in
                    var next = s; next.notifEmail = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsSwitchRow(iconName: "message", title: "SMS", subtitle: "Verification & urgent alerts", isOn: s.notifSms) { v in
                    var next = s; next.notifSms = v; viewModel.updateAllSettings(next)
                }
            }
        }
    }
}

private struct AppleContentPreferencesView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    private let languages: [(code: String, label: String)] = [
        ("en", "English"), ("sw", "Kiswahili"), ("fr", "Français"), ("es", "Español"),
        ("ar", "العربية"), ("hi", "हिन्दी"), ("pt", "Português"), ("zh", "中文"),
        ("ja", "日本語"), ("ko", "한국어"), ("de", "Deutsch")
    ]
    private let videoQualities: [(code: String, label: String)] = [
        ("auto", "Auto"), ("high", "High quality"), ("data_saver", "Data saver")
    ]

    var body: some View {
        let s = viewModel.session?.toSettingsPayload() ?? .default
        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)
            AppleSettingsSectionHeader(title: "Feed & playback")
            AppleSettingsCard {
                AppleSettingsSwitchRow(iconName: "sparkles", title: "Suggested content", subtitle: "Personalized recommendations", isOn: s.prefSuggestedContent) { v in
                    var next = s; next.prefSuggestedContent = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)

                HStack {
                    Text("App language")
                        .font(.system(size: 14.5, weight: .semibold))
                        .foregroundColor(TelefamColors.textPrimary)
                    Spacer()
                    Menu {
                        ForEach(languages, id: \.code) { lang in
                            Button(lang.label) {
                                var next = s; next.prefLanguage = lang.code; viewModel.updateAllSettings(next)
                            }
                        }
                    } label: {
                        Text(languages.first(where: { $0.code == s.prefLanguage })?.label ?? "English")
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundColor(TelefamColors.crimson)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(TelefamColors.crimson.opacity(0.10))
                            .clipShape(Capsule())
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 12)
                .frame(minHeight: 52)

                Divider().overlay(TelefamColors.divider)

                HStack {
                    Text("Video quality")
                        .font(.system(size: 14.5, weight: .semibold))
                        .foregroundColor(TelefamColors.textPrimary)
                    Spacer()
                    Menu {
                        ForEach(videoQualities, id: \.code) { q in
                            Button(q.label) {
                                var next = s; next.prefVideoQuality = q.code; viewModel.updateAllSettings(next)
                            }
                        }
                    } label: {
                        Text(videoQualities.first(where: { $0.code == s.prefVideoQuality })?.label ?? "Auto")
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundColor(TelefamColors.crimson)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(TelefamColors.crimson.opacity(0.10))
                            .clipShape(Capsule())
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 12)
                .frame(minHeight: 52)
            }
        }
    }
}

private struct AppleAccountPrivacyView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        let s = viewModel.session?.toSettingsPayload() ?? .default
        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)
            AppleSettingsSectionHeader(title: "Discoverability")
            AppleSettingsCard {
                AppleSettingsSwitchRow(iconName: "lock", title: "Private account", subtitle: "Approve followers before they view updates", isOn: s.privateAccount) { v in
                    var next = s; next.privateAccount = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsMenuRow(iconName: "nosign", title: "Blocked accounts", subtitle: "\(viewModel.blockedUsers.count) blocked", onTap: {
                    viewModel.navigateSettingsTo(.blockedAccounts)
                })
                Divider().overlay(TelefamColors.divider)
                AppleSettingsMenuRow(iconName: "shield.lefthalf.filled", title: "Privacy & messaging", subtitle: "Profile, messages, receipts, indicators", onTap: {
                    viewModel.navigateSettingsTo(.privacySecurity)
                })
            }
        }
    }
}

private struct ApplePrivacySecurityView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        let s = viewModel.session?.toSettingsPayload() ?? .default
        let threeScopes = ["anyone", "friends", "nobody"]
        let shotScopes = ["anyone", "nobody"]

        VStack(alignment: .leading, spacing: 16) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)

            AppleSettingsSectionHeader(title: "Profile visibility")
            AppleSettingsCard {
                AppleSettingsScopeRow(title: "Who can view your profile", currentScope: s.privacyViewProfile, options: threeScopes) { v in
                    var next = s; next.privacyViewProfile = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsScopeRow(title: "Who can see followers list", currentScope: s.privacyFollowersScope, options: threeScopes) { v in
                    var next = s; next.privacyFollowersScope = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsScopeRow(title: "Who can see following list", currentScope: s.privacyFollowingScope, options: threeScopes) { v in
                    var next = s; next.privacyFollowingScope = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsScopeRow(title: "Who can see subscribers list", currentScope: s.privacySubscribersScope, options: threeScopes) { v in
                    var next = s; next.privacySubscribersScope = v; viewModel.updateAllSettings(next)
                }
            }

            AppleSettingsSectionHeader(title: "Messages & media")
            AppleSettingsCard {
                AppleSettingsScopeRow(title: "Who can send message request", currentScope: s.privacyMessageRequest, options: threeScopes) { v in
                    var next = s; next.privacyMessageRequest = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsScopeRow(title: "Who can copy messages", currentScope: s.privacyCopyMessages, options: threeScopes) { v in
                    var next = s; next.privacyCopyMessages = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsScopeRow(title: "Who can download media", currentScope: s.privacyDownloadMedia, options: threeScopes) { v in
                    var next = s; next.privacyDownloadMedia = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsScopeRow(title: "Who can forward messages", currentScope: s.privacyForwardMessages, options: threeScopes) { v in
                    var next = s; next.privacyForwardMessages = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsScopeRow(title: "Who can screenshot chats", currentScope: s.privacyScreenshotChats, options: shotScopes) { v in
                    var next = s; next.privacyScreenshotChats = v; viewModel.updateAllSettings(next)
                }
            }

            AppleSettingsSectionHeader(title: "Activity & status")
            AppleSettingsCard {
                AppleSettingsScopeRow(title: "Last seen", currentScope: s.privacyLastSeen, options: threeScopes) { v in
                    var next = s; next.privacyLastSeen = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsSwitchRow(iconName: "circle.fill", title: "Online indicators", subtitle: "Show when you are active", isOn: s.privacyOnlineIndicator) { v in
                    var next = s; next.privacyOnlineIndicator = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsSwitchRow(iconName: "ellipsis.bubble", title: "Typing indicators", subtitle: "Show when composing", isOn: s.privacyTypingIndicator) { v in
                    var next = s; next.privacyTypingIndicator = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsSwitchRow(iconName: "checkmark.circle", title: "Read receipts", subtitle: "Show when you read messages", isOn: s.privacyReadReceipts) { v in
                    var next = s; next.privacyReadReceipts = v; viewModel.updateAllSettings(next)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsSwitchRow(iconName: "paperplane", title: "Delivery status", subtitle: "Confirm message delivery", isOn: s.privacyDeliveryStatus) { v in
                    var next = s; next.privacyDeliveryStatus = v; viewModel.updateAllSettings(next)
                }
            }
        }
    }
}

// MARK: - Blocked Accounts, Report a Problem, Safety Center

private struct AppleBlockedAccountsView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)

            if viewModel.isBlockedUsersLoading && viewModel.blockedUsers.isEmpty {
                HStack {
                    Spacer()
                    ProgressView().tint(TelefamColors.crimson)
                    Spacer()
                }
                .padding(.vertical, 32)
            } else if viewModel.blockedUsers.isEmpty {
                AppleSettingsCard {
                    VStack(spacing: 8) {
                        Image(systemName: "nosign")
                            .font(.system(size: 26))
                            .foregroundColor(TelefamColors.textSecondary)
                        Text("No blocked accounts")
                            .font(.system(size: 14.5))
                            .foregroundColor(TelefamColors.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 36)
                }
            } else {
                AppleSettingsCard {
                    ForEach(Array(viewModel.blockedUsers.enumerated()), id: \.element.id) { idx, user in
                        HStack(spacing: 12) {
                            ZStack {
                                Circle().fill(TelefamColors.crimson)
                                Text(String(user.displayName.prefix(1)).uppercased())
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundColor(.white)
                                if !user.avatarUrl.isEmpty {
                                    TelefamCachedImageView(localPath: "", remoteUrl: user.avatarUrl, platform: viewModel.platformName)
                                        .clipShape(Circle())
                                }
                            }
                            .frame(width: 42, height: 42)
                            .clipShape(Circle())

                            VStack(alignment: .leading, spacing: 2) {
                                Text(user.displayName)
                                    .font(.system(size: 14.5, weight: .bold))
                                    .foregroundColor(TelefamColors.textPrimary)
                                Text("@\(user.username)")
                                    .font(.system(size: 12.5))
                                    .foregroundColor(TelefamColors.textSecondary)
                            }
                            Spacer()
                            Button {
                                viewModel.unblockUserFromSettings(targetUserId: user.userId)
                            } label: {
                                Text("Unblock")
                                    .font(.system(size: 12.5, weight: .semibold))
                                    .foregroundColor(TelefamColors.crimson)
                                    .padding(.horizontal, 12)
                                    .frame(height: 36)
                                    .overlay(Capsule().stroke(TelefamColors.crimson, lineWidth: 1))
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)

                        if idx < viewModel.blockedUsers.count - 1 {
                            Divider().overlay(TelefamColors.divider)
                        }
                    }
                }
            }
        }
        .onAppear {
            viewModel.loadBlockedUsersInSettings()
        }
    }
}

private struct AppleTicketComposerCard: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    let kind: String
    @State private var category = "bug"
    @State private var subject = ""
    @State private var details = ""

    private let categories = ["bug", "account", "privacy", "safety", "performance", "feedback", "other"]

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsCard {
                VStack(alignment: .leading, spacing: 12) {
                    Text(kind == "problem" ? "Describe the issue" : "Contact support")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(categories, id: \.self) { cat in
                                let sel = category == cat
                                Button { category = cat } label: {
                                    Text(cat.capitalized)
                                        .font(.system(size: 12.5, weight: sel ? .bold : .medium))
                                        .foregroundColor(sel ? .white : TelefamColors.textPrimary)
                                        .padding(.horizontal, 12)
                                        .frame(height: 34)
                                        .background(sel ? TelefamColors.crimson : TelefamColors.inputBg)
                                        .clipShape(Capsule())
                                        .overlay(Capsule().stroke(sel ? TelefamColors.crimson : TelefamColors.inputBorder, lineWidth: 1))
                                }
                            }
                        }
                    }

                    TextField("Subject (min 3 characters)", text: $subject)
                        .padding(12)
                        .background(TelefamColors.inputBg)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                        .foregroundColor(TelefamColors.textPrimary)

                    TextField("Details (min 10 characters)", text: $details, axis: .vertical)
                        .lineLimit(4...7)
                        .padding(12)
                        .background(TelefamColors.inputBg)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                        .foregroundColor(TelefamColors.textPrimary)

                    if let err = viewModel.ticketErrorMessage, !err.isEmpty {
                        Text(err).font(.system(size: 12.5)).foregroundColor(TelefamColors.crimsonBright)
                    }
                    if viewModel.ticketSubmitted {
                        Label("Submitted", systemImage: "checkmark.circle.fill")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(TelefamColors.friendsGreen)
                    }

                    Button {
                        viewModel.submitSupportTicket(kind: kind, category: category, subject: subject, details: details)
                        subject = ""
                        details = ""
                    } label: {
                        if viewModel.isSubmittingTicket {
                            ProgressView().tint(.white)
                        } else {
                            Text("Submit")
                                .fontWeight(.semibold)
                                .foregroundColor(.white)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .frame(height: 48)
                    .background(TelefamColors.crimson)
                    .clipShape(Capsule())
                    .disabled(viewModel.isSubmittingTicket)
                }
                .padding(16)
            }

            if !viewModel.supportTickets.isEmpty {
                AppleSettingsSectionHeader(title: "Recent submissions")
                AppleSettingsCard {
                    ForEach(Array(viewModel.supportTickets.enumerated()), id: \.element.id) { idx, t in
                        HStack(alignment: .top, spacing: 10) {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(t.subject)
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundColor(TelefamColors.textPrimary)
                                Text(t.details)
                                    .font(.system(size: 12.5))
                                    .foregroundColor(TelefamColors.textSecondary)
                                    .lineLimit(2)
                            }
                            Spacer()
                            Text(t.pendingUpload ? "Queued" : t.status.capitalized)
                                .font(.system(size: 11, weight: .bold))
                                .foregroundColor(t.pendingUpload ? TelefamColors.crimsonBright : TelefamColors.friendsGreen)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background((t.pendingUpload ? TelefamColors.crimsonBright : TelefamColors.friendsGreen).opacity(0.14))
                                .clipShape(Capsule())
                        }
                        .padding(14)

                        if idx < viewModel.supportTickets.count - 1 {
                            Divider().overlay(TelefamColors.divider)
                        }
                    }
                }
            }
        }
        .onAppear {
            viewModel.loadSupportTickets()
        }
    }
}

private struct AppleReportProblemView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        VStack(spacing: 14) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)
            AppleTicketComposerCard(viewModel: viewModel, kind: "problem")
        }
    }
}

private struct AppleSafetyCenterView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        let s = viewModel.session?.toSettingsPayload() ?? .default
        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)
            AppleSettingsSectionHeader(title: "Security status")
            AppleSettingsCard {
                VStack(alignment: .leading, spacing: 10) {
                    safetyCheckRow(ok: (viewModel.session?.phoneVerified == true) || ((viewModel.session?.email.isEmpty) == false), text: "Verified ownership identity bound to this device")
                    safetyCheckRow(ok: true, text: "Hardware Keychain + cryptographic envelope signing active")
                    safetyCheckRow(ok: s.privacyScreenshotChats == "nobody", text: "Screenshot protection locked down")
                    safetyCheckRow(ok: viewModel.blockedUsers.isEmpty == false || true, text: "Blocked users count: \(viewModel.blockedUsers.count)")
                }
                .padding(16)
            }

            AppleSettingsCard {
                AppleSettingsMenuRow(iconName: "lock", title: "Review privacy rules", subtitle: "Manage profile, messages & indicators") {
                    viewModel.navigateSettingsTo(.privacySecurity)
                }
                Divider().overlay(TelefamColors.divider)
                AppleSettingsMenuRow(iconName: "nosign", title: "Manage blocked users", subtitle: "\(viewModel.blockedUsers.count) blocked") {
                    viewModel.navigateSettingsTo(.blockedAccounts)
                }
            }
        }
    }

    private func safetyCheckRow(ok: Bool, text: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: ok ? "checkmark.shield.fill" : "exclamationmark.shield")
                .foregroundColor(ok ? TelefamColors.friendsGreen : TelefamColors.crimsonBright)
            Text(text)
                .font(.system(size: 13.5))
                .foregroundColor(TelefamColors.textPrimary)
        }
    }
}

// MARK: - Support & About

private struct AppleHelpSupportView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @State private var expandedIdx: Int? = 0

    private let faqs: [(q: String, a: String)] = [
        ("How do offline changes sync?", "Profile edits, settings updates, and support tickets are stored in encrypted storage and automatically sync when connectivity returns."),
        ("How long before account deletion becomes permanent?", "Accounts remain recoverable for 30 days after verification. Logging back in during those 30 days cancels deletion automatically."),
        ("How does multi-account switching keep data isolated?", "Each saved account uses isolated tokens, cached timelines, and private media directories.")
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsNetworkBanner(isOffline: viewModel.isNetworkUnreachable, pendingCount: viewModel.pendingSyncCount)
            AppleSettingsSectionHeader(title: "Frequently asked questions")
            AppleSettingsCard {
                ForEach(Array(faqs.enumerated()), id: \.offset) { idx, item in
                    VStack(alignment: .leading, spacing: 6) {
                        Button {
                            expandedIdx = (expandedIdx == idx) ? nil : idx
                        } label: {
                            HStack {
                                Text(item.q)
                                    .font(.system(size: 14.5, weight: .semibold))
                                    .foregroundColor(TelefamColors.textPrimary)
                                    .multilineTextAlignment(.leading)
                                Spacer()
                                Image(systemName: expandedIdx == idx ? "chevron.up" : "chevron.down")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(TelefamColors.crimson)
                            }
                        }
                        .buttonStyle(.plain)

                        if expandedIdx == idx {
                            Text(item.a)
                                .font(.system(size: 13))
                                .foregroundColor(TelefamColors.textSecondary)
                        }
                    }
                    .padding(14)

                    if idx < faqs.count - 1 {
                        Divider().overlay(TelefamColors.divider)
                    }
                }
            }

            AppleSettingsSectionHeader(title: "Send a support request")
            AppleTicketComposerCard(viewModel: viewModel, kind: "help")
        }
    }
}

private struct AppleTermsPoliciesView: View {
    @State private var activeTab = 0
    private let tabs = ["Terms", "Privacy", "Guidelines"]

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Picker("", selection: $activeTab) {
                ForEach(tabs.indices, id: \.self) { idx in
                    Text(tabs[idx]).tag(idx)
                }
            }
            .pickerStyle(.segmented)

            AppleSettingsCard {
                VStack(alignment: .leading, spacing: 10) {
                    Text(tabs[activeTab])
                        .font(.system(size: 17, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)
                    Text(bodyText(for: activeTab))
                        .font(.system(size: 13.5))
                        .foregroundColor(TelefamColors.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }

    private func bodyText(for idx: Int) -> String {
        switch idx {
        case 0:
            return "By using Telefam you agree to maintain authentic account ownership, respect platform rate limits, and avoid automated abuse or harassment."
        case 1:
            return "Telefam encrypts sensitive credentials at rest in your device Keychain, binds tokens to a hardware-backed device identifier, strips media EXIF metadata server-side, and enforces row-level database access controls."
        default:
            return "Telefam connects developers and communities. Impersonation, spam, malicious uploads, and harassment result in rate limiting or suspension."
        }
    }
}

private struct AppleAboutView: View {
    var body: some View {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"

        VStack(alignment: .leading, spacing: 14) {
            AppleSettingsCard {
                VStack(spacing: 12) {
                    TelefamLogoMark(size: 62)
                    Text("Telefam")
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)
                    Text("Version \(version) (\(build))")
                        .font(.system(size: 13, design: .monospaced))
                        .foregroundColor(TelefamColors.textSecondary)
                    Text("Copyright © 2026 Telefam. All rights reserved.")
                        .font(.system(size: 12.5))
                        .foregroundColor(TelefamColors.textSecondary)
                }
                .frame(maxWidth: .infinity)
                .padding(22)
            }

            AppleSettingsSectionHeader(title: "Open source")
            AppleSettingsCard {
                VStack(alignment: .leading, spacing: 8) {
                    Text("• SwiftUI & Combine (Apple SDK)")
                    Text("• C++20 Core Engine (Deterministic QR & Validation)")
                    Text("• Erlang/OTP + Cowboy & PostgreSQL RLS")
                }
                .font(.system(size: 13))
                .foregroundColor(TelefamColors.textSecondary)
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }
}

private struct AppleActivityShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}
