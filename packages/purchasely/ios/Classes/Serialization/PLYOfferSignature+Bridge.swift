//
//  PLYOfferSignature+Bridge.swift
//  Serializes a PLYOfferSignature for the React Native bridge.
//  Ported from PLYOfferSignature+Hybrid.m. The key set, the per-key absence
//  policy and the value types are a client contract — see
//  SerializationContractTests and types.ts.
//
//  The public Objective-C `asDictionary` selector forwards here for
//  compatibility; `bridgeDictionary()` is the typed Swift implementation.
//

import Foundation
import Purchasely

extension PLYOfferSignature {

    @objc(asDictionary)
    func hybridAsDictionary() -> NSDictionary {
        bridgeDictionary() as NSDictionary
    }

    func bridgeDictionary() -> [String: Any] {
        var dict: [String: Any] = [:]

        dict["planVendorId"] = planVendorId
        dict["identifier"] = identifier
        dict["signature"] = signature
        dict["keyIdentifier"] = keyIdentifier

        // nonce (Foundation.UUID) and timestamp (Double) are non-optional on
        // PLYOfferSignature — the Objective-C guards were dead code on a
        // never-nil value (Constraint 6). Both keys are unconditional.
        dict["nonce"] = nonce.uuidString
        dict["timestamp"] = timestamp

        return dict
    }
}
