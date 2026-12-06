//
//  LogServices.swift
//  Trop
//
//  Created by 686udjie on 26/11/2026.
//

extension Log {
    static var lyrics: AppLogger { make("Lyrics", file: "services", redact: true) }
}
