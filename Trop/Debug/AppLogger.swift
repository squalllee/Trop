// Privacy-minimized logger. Upstream Trop by 686udjie; GPL-3.0.
import OSLog

struct AppLogger {
    let logger: Logger
    let category: String
    var writesToDisk = false
    var redact = true
    func debug(_ message: @autoclosure () -> String) {}
    func info(_ message: @autoclosure () -> String) {}
    func notice(_ message: @autoclosure () -> String) {}
    func warning(_ message: @autoclosure () -> String) { logger.warning("Operation warning") }
    func error(_ message: @autoclosure () -> String) { logger.error("Operation failed") }
    func fault(_ message: @autoclosure () -> String) { logger.fault("Operation failed") }
}
