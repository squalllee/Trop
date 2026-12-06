//
//  SwiftyTubeLog.swift
//  SwiftyTube
//
//  Created by 686udjie on 03/10/2026.
//

import Foundation
import os

/// Library logging. Set `handler` to capture, else os.Logger (subsystem "SwiftyTube").
public enum SwiftyTubeLog: Sendable {
    public static var handler: (@Sendable (String, Level) -> Void)?

    public enum Level: String, Sendable {
        case debug
        case info
        case notice
        case error
    }

    private static let logger = Logger(subsystem: "SwiftyTube", category: "InnerTube")

    public static func debug(_ message: String) {
        emit(message, level: .debug)
    }

    public static func info(_ message: String) {
        emit(message, level: .info)
    }

    public static func notice(_ message: String) {
        emit(message, level: .notice)
    }

    public static func error(_ message: String) {
        emit(message, level: .error)
    }

    private static func emit(_ message: String, level: Level) {
        // Deliberately discard payloads: URLs, search terms and server bodies
        // must not escape through either an app handler or the OS log.
    }

}
