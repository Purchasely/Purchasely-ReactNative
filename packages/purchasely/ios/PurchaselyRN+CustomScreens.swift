//
//  PurchaselyRN+CustomScreens.swift
//  Custom Screens: the app's React component shown as a step of a Purchasely
//  flow, on the app's React instance so it shares the app's JS state.
//

import Foundation
import UIKit
import React
#if SWIFT_PACKAGE
import ReactNativePurchaselyBridge
#endif
import Purchasely

extension PurchaselyRN {

    /// customScreenId → the presentation of a Custom Screen on display.
    static var customScreenPresentations: [String: any PLYPresentation] = [:]

    @objc(setCustomScreenProvider:resolve:reject:)
    func setCustomScreenProvider(
        _ componentName: String,
        resolve: @escaping RCTPromiseResolveBlock,
        reject: @escaping RCTPromiseRejectBlock
    ) {
        guard !componentName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            reject("ARG_INVALID", "setCustomScreenProvider: componentName cannot be blank", nil)
            return
        }
        DispatchQueue.main.async {
            // The SDK keeps the delegate.
            Purchasely.setCustomScreenViewControllerDelegate(CustomScreenProvider(componentName: componentName))
            resolve(nil)
        }
    }

    @objc(removeCustomScreenProvider)
    func removeCustomScreenProvider() {
        DispatchQueue.main.async {
            Purchasely.removeCustomScreenViewControllerDelegate()
        }
    }

    @objc(executeConnection:connectionId:)
    func executeConnection(_ customScreenId: String, connectionId: String?) {
        guard let presentation = Self.customScreen(customScreenId, call: "executeConnection") else { return }
        let connection = connectionId.flatMap { id in presentation.connections.first { $0.id == id } }
        if let connectionId, connection == nil {
            PLYRNLogWarn("[Purchasely] executeConnection ignored: no connection \(connectionId) on \(presentation.screenId)")
            return
        }
        DispatchQueue.main.async {
            presentation.executeConnection(connection)
        }
    }

    @objc(customScreenBack:)
    func customScreenBack(_ customScreenId: String) {
        guard let presentation = Self.customScreen(customScreenId, call: "customScreenBack") else { return }
        DispatchQueue.main.async {
            presentation.back()
        }
    }

    @objc(customScreenClose:)
    func customScreenClose(_ customScreenId: String) {
        guard let presentation = Self.customScreen(customScreenId, call: "customScreenClose") else { return }
        DispatchQueue.main.async {
            presentation.close()
        }
    }

    private static func customScreen(_ customScreenId: String, call: String) -> (any PLYPresentation)? {
        let presentation = withState { customScreenPresentations[customScreenId] }
        if presentation == nil {
            PLYRNLogWarn("[Purchasely] \(call) ignored: no Custom Screen \(customScreenId)")
        }
        return presentation
    }

    /// A root view of `moduleName` on the app's React host, from the root view
    /// factory of the app delegate. `RCTAppDelegate` answers `rootViewFactory`.
    /// The React Native 0.79+ templates keep an `RCTReactNativeFactory` in a
    /// Swift property that Objective-C cannot see, so `Mirror` reads it.
    static func reactRootView(moduleName: String, properties: [String: Any]) -> UIView? {
        guard let appDelegate = UIApplication.shared.delegate else { return nil }
        let getFactory = NSSelectorFromString("rootViewFactory")
        let makeView = NSSelectorFromString("viewWithModuleName:initialProperties:")

        var holders: [Any] = [appDelegate]
        var mirror: Mirror? = Mirror(reflecting: appDelegate)
        while let current = mirror {
            holders += current.children.map(\.value)
            mirror = current.superclassMirror
        }
        for case let holder as NSObject in holders where holder.responds(to: getFactory) {
            guard let factory = holder.perform(getFactory)?.takeUnretainedValue() as? NSObject,
                  factory.responds(to: makeView) else { continue }
            return factory.perform(makeView, with: moduleName, with: properties)?.takeUnretainedValue() as? UIView
        }
        return nil
    }
}

/// Gives the SDK a view controller that renders the registered component for
/// each Custom Screen step.
final class CustomScreenProvider: NSObject, PLYCustomScreenViewControllerDelegate {
    private let componentName: String

    init(componentName: String) {
        self.componentName = componentName
    }

    func viewController(for presentation: any PLYPresentation) -> UIViewController? {
        let customScreenId = "ply_cs_\(UUID().uuidString)"
        var props = PurchaselyRN.presentationToMap(presentation)
        props["customScreenId"] = customScreenId
        guard let rootView = PurchaselyRN.reactRootView(moduleName: componentName,
                                                        properties: ["presentation": props]) else {
            PLYRNLogWarn("[Purchasely] Custom Screen \(componentName) not shown: the app delegate has no React Native root view factory")
            return nil
        }
        PurchaselyRN.withState { PurchaselyRN.customScreenPresentations[customScreenId] = presentation }
        return CustomScreenViewController(rootView: rootView, customScreenId: customScreenId)
    }
}

final class CustomScreenViewController: UIViewController {
    private let rootView: UIView
    private let customScreenId: String

    init(rootView: UIView, customScreenId: String) {
        self.rootView = rootView
        self.customScreenId = customScreenId
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { nil }

    override func loadView() {
        view = rootView
    }

    deinit {
        let customScreenId = customScreenId
        _ = PurchaselyRN.withState { PurchaselyRN.customScreenPresentations.removeValue(forKey: customScreenId) }
    }
}
