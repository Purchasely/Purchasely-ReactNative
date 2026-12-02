//
//  BridgeCustomScreensTests.swift
//  Unit tests for PurchaselyRN+CustomScreens.swift: the navigation calls a
//  Custom Screen makes reach its presentation, through the customScreenId
//  registry.
//
//  `PLYConnection` has no public initializer, so a presentation double cannot
//  carry a named connection: the named connection that runs is covered by the
//  Android bridge tests.
//

import XCTest
@testable import react_native_purchasely
import Purchasely

/// Records the navigation calls the bridge makes on a Custom Screen presentation.
private final class RecordingPresentation: NSObject, PLYPresentation {
    var screenId: String = "custom-screen"
    var language: String = "en"
    var placementId: String?
    var audienceId: String?
    var abTestId: String?
    var abTestVariantId: String?
    var campaignId: String?
    var flowId: String?
    var type: PLYPresentationType = .client
    var controller: PLYPresentationViewController? { nil }
    var plans: [PLYPresentationPlan] = []
    var metadata: PLYPresentationMetadata? { nil }
    var backgroundColor: UIColor? { nil }
    var height: Int = 0
    var transition: PLYTransition { .fullScreen }
    var connections: Set<PLYConnection> = []
    var isFlow: Bool = true
    var onPresented: (((any PLYPresentation)?, Error?) -> Void)?
    var onCloseRequested: (() -> Void)?
    var onDismissed: ((PLYPresentationOutcome) -> Void)?

    private(set) var executedConnectionIds: [String?] = []
    private(set) var backCount = 0
    private(set) var closeCount = 0

    func display(from sourceViewController: UIViewController?) {}
    func display(from sourceViewController: UIViewController?, transitionType: PLYTransition?) {}
    func close() { closeCount += 1 }
    func back() { backCount += 1 }
    func exposed() {}
    func executeConnection(_ connection: PLYConnection?) { executedConnectionIds.append(connection?.id) }
    func preload(completion: @escaping ((any PLYPresentation)?, Error?) -> Void) {}
}

final class BridgeCustomScreensTests: XCTestCase {

    private let customScreenId = "ply_cs_test"
    private let bridge = PurchaselyRN()
    private let presentation = RecordingPresentation()

    override func setUp() {
        super.setUp()
        PurchaselyRN.withState { PurchaselyRN.customScreenPresentations[customScreenId] = presentation }
    }

    override func tearDown() {
        _ = PurchaselyRN.withState { PurchaselyRN.customScreenPresentations.removeValue(forKey: customScreenId) }
        super.tearDown()
    }

    /// The bridge calls the presentation on the main queue: let the calls it queued run.
    private func drainMainQueue() {
        let drained = expectation(description: "main queue drained")
        DispatchQueue.main.async { drained.fulfill() }
        wait(for: [drained], timeout: 1)
    }

    func testExecuteConnectionWithNoConnectionIdRunsTheDefaultConnection() {
        bridge.executeConnection(customScreenId, connectionId: nil)
        drainMainQueue()

        XCTAssertEqual(presentation.executedConnectionIds, [nil])
    }

    func testExecuteConnectionIgnoresAConnectionTheCustomScreenDoesNotHave() {
        bridge.executeConnection(customScreenId, connectionId: "missing")
        drainMainQueue()

        XCTAssertTrue(presentation.executedConnectionIds.isEmpty)
    }

    func testCustomScreenBackGoesBackFromTheCustomScreen() {
        bridge.customScreenBack(customScreenId)
        drainMainQueue()

        XCTAssertEqual(presentation.backCount, 1)
    }

    func testCustomScreenCloseClosesTheCustomScreen() {
        bridge.customScreenClose(customScreenId)
        drainMainQueue()

        XCTAssertEqual(presentation.closeCount, 1)
    }

    func testNavigationCallsIgnoreAnUnknownCustomScreenId() {
        bridge.executeConnection("ply_cs_unknown", connectionId: nil)
        bridge.customScreenBack("ply_cs_unknown")
        bridge.customScreenClose("ply_cs_unknown")
        drainMainQueue()

        XCTAssertTrue(presentation.executedConnectionIds.isEmpty)
        XCTAssertEqual(presentation.backCount, 0)
        XCTAssertEqual(presentation.closeCount, 0)
    }

    func testCustomScreenViewControllerReleasesItsPresentationWhenDeallocated() {
        _ = CustomScreenViewController(rootView: UIView(), customScreenId: customScreenId)

        XCTAssertNil(PurchaselyRN.withState { PurchaselyRN.customScreenPresentations[customScreenId] })
    }
}
