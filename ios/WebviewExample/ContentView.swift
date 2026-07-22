import SwiftUI
import WebKit

private let hostedPageURL = URL(string: "https://app.volley.nz/checkout?request_id=7dldk6RLC9lg9VFSkBqDJ")!

// MARK: - Completion payload

// The page sends { type: "complete", status, bank, paymentId } on a terminal
// payment. Redirect messages ({ type: "redirect", url }) are handled separately
// and never decoded into this.
struct VolleyResult: Decodable {
    let status: String
    let bank: String?
    let paymentId: String?
}

// MARK: - Checkout

struct ContentView: View {
    @State private var showPay = false
    @State private var result: VolleyResult?

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Button("Pay by bank") {
                result = nil
                showPay = true
            }
            if let result { resultBanner(result) }
        }
        .padding(20)
        .background(.background, in: RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(.quaternary))
        .padding()
        .sheet(isPresented: $showPay) {
            PaymentSheet(url: hostedPageURL) { r in
                result = r
                // Don't trust this as proof — confirm server-side. Delay close so
                // the success screen is visible before the sheet drops.
                DispatchQueue.main.asyncAfter(deadline: .now() + 3) {
                    showPay = false
                }
            } onClose: {
                showPay = false
            }
        }
    }

    @ViewBuilder
    private func resultBanner(_ r: VolleyResult) -> some View {
        let ok = r.status == "succeeded"
        HStack(spacing: 10) {
            Image(systemName: ok ? "checkmark.circle.fill" : "xmark.circle.fill")
                .foregroundStyle(ok ? .green : .red)
            VStack(alignment: .leading, spacing: 2) {
                Text(r.status.capitalized).font(.subheadline.weight(.medium))
                if let bank = r.bank {
                    Text(bank).font(.caption).foregroundStyle(.secondary)
                }
            }
            Spacer()
        }
        .padding(12)
        .background((ok ? Color.green : .red).opacity(0.1), in: RoundedRectangle(cornerRadius: 10))
    }
}

struct PaymentSheet: View {
    let url: URL
    let onResult: (VolleyResult) -> Void
    let onClose: () -> Void

    var body: some View {
        NavigationStack {
            WebView(url: url, onResult: onResult)
                .ignoresSafeArea(edges: .bottom)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Close", action: onClose)
                    }
                }
        }
        .presentationDetents([.large])
    }
}

// MARK: - WebView + message bridge

struct WebView: UIViewRepresentable {
    let url: URL
    let onResult: (VolleyResult) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onResult: onResult) }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.userContentController.add(context.coordinator, name: "volleyWebview")
        let web = WKWebView(frame: .zero, configuration: config)
        #if DEBUG
        web.isInspectable = true
        #endif
        
        var request = URLRequest(url: url)
        request.setValue("https://volley.nz", forHTTPHeaderField: "Referer")
        web.load(request)
        
        return web
    }

    func updateUIView(_ web: WKWebView, context: Context) {}

    static func dismantleUIView(_ web: WKWebView, coordinator: Coordinator) {
        web.configuration.userContentController.removeScriptMessageHandler(forName: "volleyWebview")
    }

    final class Coordinator: NSObject, WKScriptMessageHandler {
        let onResult: (VolleyResult) -> Void
        init(onResult: @escaping (VolleyResult) -> Void) { self.onResult = onResult }

        // One channel from the page. Messages arrive as a dictionary with a
        // "type": "redirect" (open the bank URL) or "complete" (payment done).
        func userContentController(_ ucc: WKUserContentController, didReceive message: WKScriptMessage) {
            guard message.name == "volleyWebview",
                  let body = message.body as? [String: Any],
                  let type = body["type"] as? String
            else { return }

            switch type {
            case "redirect":
                // The page won't navigate the webview to the bank; it hands us the
                // URL so we open it natively (a WebView can't hand off to the bank app).
                if let urlString = body["url"] as? String,
                   let url = URL(string: urlString) {
                    UIApplication.shared.open(url)
                }

            case "complete":
                guard let data = try? JSONSerialization.data(withJSONObject: body),
                      let result = try? JSONDecoder().decode(VolleyResult.self, from: data)
                else { return }
                
                print(result)
                onResult(result)

            default:
                break
            }
        }
    }
}
