//
//  UIColor+PLYHex.swift
//  Optional-input Swift wrapper around the shared UIColor+PLYHelper.m parser.
//  The Objective-C category keeps the published `ply_fromHex:` selector and
//  the single parser implementation used by both bridge consumers.
//

import UIKit
#if SWIFT_PACKAGE
import ReactNativePurchaselyBridge
#endif

extension UIColor {

    /// Returns nil for any string it cannot parse. Never traps: the input is
    /// backend data, not a local constant.
    static func ply_fromHex(_ hex: String?) -> UIColor? {
        guard let hex else { return nil }
        return UIColor.ply_(fromHex: hex)
    }
}
