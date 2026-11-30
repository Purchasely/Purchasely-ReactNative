//
//  PLYProduct+Bridge.swift
//  Serializes a PLYProduct for the React Native bridge.
//  Ported from PLYProduct+Hybrid.m. The key set, the per-key absence policy and
//  the value types are a client contract — see SerializationContractTests and
//  types.ts.
//
//  `bridgeDictionary()` is the typed Swift implementation. The public
//  Objective-C `asDictionary` selector forwards here for compatibility.
//

import Foundation
import Purchasely

extension PLYProduct {

    @objc(asDictionary)
    func hybridAsDictionary() -> NSDictionary {
        bridgeDictionary() as NSDictionary
    }

    func bridgeDictionary() -> [String: Any] {
        var dict: [String: Any] = [:]

        dict["vendorId"] = vendorId

        // plans is a NON-optional array (Constraint 6): always emit the key,
        // even as [] — PLYProduct+Hybrid.m:18-23 always sets it.
        dict["plans"] = plans.map { $0.bridgeDictionary() }

        if let name {
            dict["name"] = name
        }

        return dict
    }
}
