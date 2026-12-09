import Flutter
import Security
import UIKit

@main
@objc class AppDelegate: FlutterAppDelegate, FlutterImplicitEngineDelegate {
  override func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
  ) -> Bool {
    return super.application(application, didFinishLaunchingWithOptions: launchOptions)
  }

  func didInitializeImplicitFlutterEngine(_ engineBridge: FlutterImplicitEngineBridge) {
    GeneratedPluginRegistrant.register(with: engineBridge.pluginRegistry)
    if let registrar = engineBridge.pluginRegistry.registrar(forPlugin: "DeviceKeysPlugin") {
      DeviceKeysPlugin.register(with: registrar)
    }
  }
}

/// The Yemen ID device key (spec §6.2): a P-256 key created in the Secure Enclave. It
/// signs requests and decisions and runs ECDH for authenticator secrets; the private
/// key never leaves the enclave. The simulator has no enclave: there it is a Keychain key.
final class DeviceKeysPlugin: NSObject, FlutterPlugin {
  private static let tag = "ai.motabiq.yemenid.device-key".data(using: .utf8)!

  enum KeyError: Error {
    case badArguments, noKey, noPublicKey
    case keychain(OSStatus)
  }

  static func register(with registrar: FlutterPluginRegistrar) {
    let channel = FlutterMethodChannel(name: "ai.motabiq.yemenid/device_keys", binaryMessenger: registrar.messenger())
    registrar.addMethodCallDelegate(DeviceKeysPlugin(), channel: channel)
  }

  func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
    do {
      let args = call.arguments as? [String: Any]
      switch call.method {
      case "create":
        result(try create())
      case "publicKey":
        result(try loadKey().map { try coordinates(of: $0) })
      case "sign":
        guard let data = args?["data"] as? FlutterStandardTypedData else { throw KeyError.badArguments }
        result(FlutterStandardTypedData(bytes: try sign(data.data)))
      case "agree":
        guard let x = args?["x"] as? FlutterStandardTypedData, let y = args?["y"] as? FlutterStandardTypedData else {
          throw KeyError.badArguments
        }
        result(FlutterStandardTypedData(bytes: try agree(x: x.data, y: y.data)))
      case "delete":
        delete()
        result(nil)
      case "isHardwareBacked":
        #if targetEnvironment(simulator)
          result(false)
        #else
          result(true)
        #endif
      default:
        result(FlutterMethodNotImplemented)
      }
    } catch {
      result(FlutterError(code: "DEVICE_KEY", message: String(describing: error), details: nil))
    }
  }

  private func create() throws -> [String: Any] {
    delete()
    var error: Unmanaged<CFError>?
    var privateAttrs: [String: Any] = [
      kSecAttrIsPermanent as String: true,
      kSecAttrApplicationTag as String: Self.tag,
    ]
    var attrs: [String: Any] = [
      kSecAttrKeyType as String: kSecAttrKeyTypeECSECPrimeRandom,
      kSecAttrKeySizeInBits as String: 256,
    ]
    #if targetEnvironment(simulator)
      privateAttrs[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
    #else
      guard let access = SecAccessControlCreateWithFlags(
        kCFAllocatorDefault, kSecAttrAccessibleWhenUnlockedThisDeviceOnly, .privateKeyUsage, &error)
      else { throw error!.takeRetainedValue() as Error }
      privateAttrs[kSecAttrAccessControl as String] = access
      attrs[kSecAttrTokenID as String] = kSecAttrTokenIDSecureEnclave
    #endif
    attrs[kSecPrivateKeyAttrs as String] = privateAttrs
    guard let key = SecKeyCreateRandomKey(attrs as CFDictionary, &error) else {
      throw error!.takeRetainedValue() as Error
    }
    return try coordinates(of: key)
  }

  private func loadKey() throws -> SecKey? {
    let query: [String: Any] = [
      kSecClass as String: kSecClassKey,
      kSecAttrApplicationTag as String: Self.tag,
      kSecAttrKeyType as String: kSecAttrKeyTypeECSECPrimeRandom,
      kSecReturnRef as String: true,
    ]
    var item: CFTypeRef?
    let status = SecItemCopyMatching(query as CFDictionary, &item)
    if status == errSecItemNotFound { return nil }
    guard status == errSecSuccess, let found = item else { throw KeyError.keychain(status) }
    return (found as! SecKey)
  }

  private func requireKey() throws -> SecKey {
    guard let key = try loadKey() else { throw KeyError.noKey }
    return key
  }

  /// Public key as JWK coordinates: the external form is 0x04 || X || Y.
  private func coordinates(of key: SecKey) throws -> [String: Any] {
    guard let pub = SecKeyCopyPublicKey(key) else { throw KeyError.noPublicKey }
    var error: Unmanaged<CFError>?
    guard let data = SecKeyCopyExternalRepresentation(pub, &error) as Data? else {
      throw error!.takeRetainedValue() as Error
    }
    return [
      "x": FlutterStandardTypedData(bytes: data.subdata(in: 1..<33)),
      "y": FlutterStandardTypedData(bytes: data.subdata(in: 33..<65)),
    ]
  }

  /// ECDSA P-256 / SHA-256 over the message; X9.62 DER.
  private func sign(_ message: Data) throws -> Data {
    var error: Unmanaged<CFError>?
    guard let sig = SecKeyCreateSignature(try requireKey(), .ecdsaSignatureMessageX962SHA256, message as CFData, &error)
    else { throw error!.takeRetainedValue() as Error }
    return sig as Data
  }

  /// Raw ECDH shared secret Z with the sender's ephemeral key.
  private func agree(x: Data, y: Data) throws -> Data {
    var point = Data([0x04])
    point.append(x)
    point.append(y)
    var error: Unmanaged<CFError>?
    let attrs: [String: Any] = [
      kSecAttrKeyType as String: kSecAttrKeyTypeECSECPrimeRandom,
      kSecAttrKeyClass as String: kSecAttrKeyClassPublic,
      kSecAttrKeySizeInBits as String: 256,
    ]
    guard let peer = SecKeyCreateWithData(point as CFData, attrs as CFDictionary, &error) else {
      throw error!.takeRetainedValue() as Error
    }
    guard let secret = SecKeyCopyKeyExchangeResult(
      try requireKey(), .ecdhKeyExchangeStandard, peer, [:] as CFDictionary, &error) as Data?
    else { throw error!.takeRetainedValue() as Error }
    return secret
  }

  private func delete() {
    SecItemDelete([kSecClass as String: kSecClassKey, kSecAttrApplicationTag as String: Self.tag] as CFDictionary)
  }
}
