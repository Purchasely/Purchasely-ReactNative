//
//  PLYSubscription+Bridge.swift
//  Serializes a PLYSubscription for the React Native bridge.
//  Preserves the wire shape from the former PLYSubscription+Hybrid.m category.
//

import Foundation
import Purchasely

extension PLYSubscription {

    func asDictionary() -> [String: Any] {
        var dict: [String: Any] = [
            "plan": plan.asDictionary(),
            "product": product.asDictionary(),
            "subscriptionSource": subscriptionSource.rawValue,
        ]

        let dateFormatter = DateFormatter()
        dateFormatter.dateFormat = "yyyy-MM-dd'T'HH:mm:ssZ"

        if let nextRenewalDate {
            dict["nextRenewalDate"] = dateFormatter.string(from: nextRenewalDate)
        }

        if let cancelledDate {
            dict["cancelledDate"] = dateFormatter.string(from: cancelledDate)
        }

        if let commitmentProgress {
            dict["commitmentProgress"] = [
                "billingPeriodNumber": commitmentProgress.billingPeriodNumber,
                "totalBillingPeriods": commitmentProgress.totalBillingPeriods,
                "commitmentExpiresDate": dateFormatter.string(from: commitmentProgress.commitmentExpiresDate),
                "commitmentPrice": commitmentProgress.commitmentPrice,
            ]
        }

        return dict
    }
}
