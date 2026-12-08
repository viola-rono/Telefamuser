import AuthenticationServices
import SwiftUI

@main
struct TelefamWatchApp: App {
    @StateObject private var viewModel = AppleAuthViewModel()

    var body: some Scene {
        WindowGroup {
            WatchAuthView(viewModel: viewModel)
        }
    }
}

struct WatchAuthView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        ScrollView {
            VStack(spacing: 10) {
                TelefamBrandHeader(logoSize: 42)

                switch viewModel.step {
                case .phoneEntry:
                    TextField("\(viewModel.selectedCountry?.dialCode ?? "+254") Phone", text: $viewModel.phoneInput)
                        .textContentType(.telephoneNumber)

                    GlossyRedPillButton(
                        title: "Send OTP",
                        isLoading: viewModel.isLoading,
                        isDisabled: viewModel.phoneInput.isEmpty,
                        action: viewModel.submitPhone
                    ) {
                        PaperPlaneShape().fill(.white).frame(width: 14, height: 14)
                    }

                    SignInWithAppleButton(.continue) { request in
                        viewModel.prepareAppleSignInRequest(request)
                    } onCompletion: { result in
                        viewModel.handleAppleSignInCompletion(result)
                    }
                    .frame(height: 40)

                case .otpVerification:
                    Text(viewModel.formattedPhone)
                        .font(.caption2.bold())
                        .foregroundColor(TelefamColors.crimsonBright)

                    TextField("6-digit OTP", text: $viewModel.otpCode)
                        .onChange(of: viewModel.otpCode) { newVal in
                            viewModel.otpCode = String(newVal.filter(\.isNumber).prefix(6))
                        }

                    GlossyRedPillButton(
                        title: "Verify OTP",
                        isLoading: viewModel.isLoading,
                        isDisabled: viewModel.otpCode.count != 6,
                        action: viewModel.verifyOtp
                    ) {
                        Image(systemName: "checkmark").foregroundColor(.white)
                    }

                    if viewModel.remainingSeconds > 0 {
                        Text(viewModel.cooldownFormatted)
                            .font(.caption2.monospacedDigit())
                            .foregroundColor(TelefamColors.crimsonBright)
                    }

                case .authenticated:
                    let displayName = viewModel.session?.displayName ?? "telefamuser"
                    let username = viewModel.session?.username ?? "telefamuser"
                    Text(displayName.isEmpty ? "telefamuser" : displayName)
                        .font(.headline)
                        .foregroundColor(.white)
                    Text("@\(username.isEmpty ? "telefamuser" : username)")
                        .font(.caption2.monospaced())
                        .foregroundColor(TelefamColors.crimsonBright)
                    Button("Sign Out", action: viewModel.signOut)
                        .tint(TelefamColors.crimson)
                }

                if viewModel.isNetworkUnreachable {
                    Label("No internet", systemImage: "wifi.slash")
                        .font(.caption2)
                        .foregroundColor(TelefamColors.crimsonBright)
                } else if let err = viewModel.errorMessage {
                    Text(err)
                        .font(.caption2)
                        .foregroundColor(TelefamColors.crimsonBright)
                }
            }
            .padding(.horizontal, 6)
        }
        .background(TelefamColors.black)
    }
}
