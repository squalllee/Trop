//
//  LyricsMenuSheet.swift
//  Trop
//
//  Created by 686udjie on 24/08/2026.
//

import SwiftUI

/// Shown from the lyrics page's ⋮ button.
struct LyricsMenuSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.settingsStore) private var settings
    private let np = NowPlaying.shared

    @State private var showOffsetEditor = false
    @State private var showEditSheet = false

    var body: some View {
        @Bindable var settings = settings

        SheetChrome {
            Group {
                actionGrid

                MenuCard {
                        offsetRow
                        Divider()
                        Toggle(isOn: $settings.showIntervalIndicator) {
                            HStack(spacing: 14) {
                                Image(systemName: "text.quote")
                                    .font(.system(size: 18))
                                    .foregroundStyle(settings.accentColor)
                                    .frame(width: 26)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Show Interval Indicator")
                                        .font(.body)
                                        .foregroundStyle(.primary)
                                    Text("Shows a progress ring during long instrumental gaps")
                                        .font(.footnote)
                                        .foregroundStyle(.secondary)
                                }
                            }
                        }
                        .tint(settings.accentColor)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 12)

                        Divider()

                        Toggle(isOn: $settings.romanizeCurrentTrack) {
                            HStack(spacing: 14) {
                                Image(systemName: "globe")
                                    .font(.system(size: 18))
                                    .foregroundStyle(settings.accentColor)
                                    .frame(width: 26)
                                Text("Romanize Current Track")
                                    .font(.body)
                                    .foregroundStyle(.primary)
                            }
                        }
                        .tint(settings.accentColor)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 12)
                }
            }
            .navigationTitle("Lyrics")
        }
        .sheet(isPresented: $showOffsetEditor) {
            LyricsOffsetSheet()
        }
        .sheet(isPresented: $showEditSheet) {
            EditLyricsSheet(videoId: np.videoId ?? "", songTitle: np.title)
        }
    }

    // MARK: - Actions (Edit / Refetch / Search / Copy)

    private var actionGrid: some View {
        HStack(spacing: 1) {
            actionButton(icon: "square.and.pencil", label: "Edit") {
                showEditSheet = true
            }
            actionButton(icon: "doc.on.doc", label: "Copy") {
                copyLyrics()
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
    }

    private func actionButton(icon: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 8) {
                Image(systemName: icon)
                    .font(.system(size: 19, weight: .medium))
                    .foregroundStyle(settings.accentColor)
                Text(LocalizedStringKey(label))
                    .font(.caption)
                    .foregroundStyle(.primary)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .background(Color(.secondarySystemGroupedBackground))
    }

    private func copyLyrics() {
        guard let videoId = np.videoId else { return }
        Task {
            if let text = await LyricsService.shared.plainTextForCopy(videoId: videoId) {
                UIPasteboard.general.string = text
            }
        }
    }

    // MARK: - Offset Row

    private var offsetRow: some View {
        Button {
            showOffsetEditor = true
        } label: {
            HStack(spacing: 14) {
                Image(systemName: "forward")
                    .font(.system(size: 18))
                    .foregroundStyle(settings.accentColor)
                    .frame(width: 26)
                Text("Lyric Offset")
                    .font(.body)
                    .foregroundStyle(.primary)
                Spacer()
                offsetValueLabel
                    .font(.footnote)
                    .lineLimit(1)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    /// Signed value like "+1.5s"; the decimal part is accent-colored when
    /// the offset is under a second. Shows "Off" when unset.
    @ViewBuilder
    private var offsetValueLabel: some View {
        let v = settings.lyricsOffsetSeconds
        if v == 0 {
            Text("Off")
                .foregroundStyle(.secondary)
        } else {
            formattedOffset(v)
        }
    }

    private func formattedOffset(_ v: Double) -> Text {
        let magnitude = trimmedDecimalString(abs(v))
        let sign = v < 0 ? "-" : "+"

        if abs(v) < 1, let dotIndex = magnitude.firstIndex(of: ".") {
            var attributed = AttributedString()

            var whole = AttributedString("\(sign)\(magnitude[..<dotIndex])")
            whole.foregroundColor = .secondary
            attributed.append(whole)

            var fraction = AttributedString(String(magnitude[dotIndex...]))
            fraction.foregroundColor = settings.accentColor
            attributed.append(fraction)

            var unit = AttributedString("s")
            unit.foregroundColor = .secondary
            attributed.append(unit)

            return Text(attributed)
        }

        return Text("\(sign)\(magnitude)s")
            .foregroundStyle(.secondary)
    }

    private func trimmedDecimalString(_ v: Double) -> String {
        var s = String(format: "%.2f", v)
        while s.hasSuffix("0") { s.removeLast() }
        if s.hasSuffix(".") { s.removeLast() }
        return s
    }
}

/// Type-a-number offset editor laid out like Metrolist's ShowOffsetDialog:
/// big forward icon, bold title, centered value field with unit suffix and
/// reset button, then a −/+ stepper slider. Changes apply live.
struct LyricsOffsetSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.settingsStore) private var settings

    /// Typed values may exceed the slider range, like Metrolist's ±9999ms.
    private let typeLimit: Double = 10
    private let sliderRange: ClosedRange<Double> = -3...3

    @State private var textFieldValue = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                Image(systemName: "forward")
                    .font(.system(size: 40))
                    .foregroundStyle(settings.accentColor)

                Text("Lyric Offset")
                    .font(.title2.bold())

                HStack(spacing: 8) {
                    TextField("0", text: $textFieldValue)
                        .font(.system(size: 34, weight: .bold))
                        .multilineTextAlignment(.center)
                        .keyboardType(.numbersAndPunctuation)
                        .frame(width: 150)
                        .fixedSize(horizontal: false, vertical: true)

                    Text("s")
                        .font(.title3.weight(.medium))
                        .foregroundStyle(.secondary)

                    if settings.lyricsOffsetSeconds != 0 {
                        Button {
                            settings.lyricsOffsetSeconds = 0
                            textFieldValue = "0"
                        } label: {
                            Image(systemName: "arrow.counterclockwise")
                                .foregroundStyle(settings.accentColor)
                                .frame(width: 36, height: 36)
                        }
                        .accessibilityLabel("Reset offset")
                    }
                }

                HStack(spacing: 4) {
                    Button {
                        bump(-0.05)
                    } label: {
                        Image(systemName: "minus")
                            .font(.body.weight(.semibold))
                            .frame(width: 40, height: 40)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)

                    Slider(
                        value: Binding(
                            get: { min(sliderRange.upperBound, max(sliderRange.lowerBound, settings.lyricsOffsetSeconds)) },
                            set: { newValue in
                                apply(newValue)
                            }
                        ),
                        in: sliderRange,
                        step: 0.1
                    )
                    .tint(settings.accentColor)

                    Button {
                        bump(0.05)
                    } label: {
                        Image(systemName: "plus")
                            .font(.body.weight(.semibold))
                            .frame(width: 40, height: 40)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }

                HStack {
                    Text("-3s")
                    Spacer()
                    Text("+3s")
                }
                .font(.footnote.weight(.medium))
                .foregroundStyle(.secondary)
                .padding(.horizontal, 48)
            }
            .padding(24)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
        .appSheetChrome([.medium])
        .onAppear {
            textFieldValue = trimmedDecimalString(settings.lyricsOffsetSeconds)
        }
        .onChange(of: textFieldValue) { _, newValue in
            handleTextInput(newValue)
        }
    }

    // MARK: - Input Handling

    private func handleTextInput(_ raw: String) {
        let cleaned = sanitize(raw)
        if cleaned != raw {
            textFieldValue = cleaned
            return
        }
        guard cleaned.isEmpty == false, cleaned != "-", cleaned != "." else {
            settings.lyricsOffsetSeconds = 0
            return
        }
        if let value = Double(cleaned) {
            settings.lyricsOffsetSeconds = min(typeLimit, max(-typeLimit, value))
        }
    }

    /// Digits only, optional leading "-", single decimal point.
    private func sanitize(_ raw: String) -> String {
        var result = ""
        var seenDot = false
        for (index, char) in raw.enumerated() {
            if char.isNumber {
                result.append(char)
            } else if char == ".", !seenDot {
                seenDot = true
                result.append(char)
            } else if char == "-", index == 0 {
                result.append(char)
            }
            if result.count >= 7 { break }
        }
        return result
    }

    private func apply(_ value: Double) {
        settings.lyricsOffsetSeconds = value
        textFieldValue = trimmedDecimalString(value)
    }

    private func bump(_ delta: Double) {
        let current = settings.lyricsOffsetSeconds
        let target = min(sliderRange.upperBound, max(sliderRange.lowerBound, current + delta))
        apply((target * 100).rounded() / 100)
    }

    private func trimmedDecimalString(_ v: Double) -> String {
        var s = String(format: "%.2f", v)
        while s.hasSuffix("0") { s.removeLast() }
        if s.hasSuffix(".") { s.removeLast() }
        return s
    }
}

// MARK: - Edit Lyrics

/// Multiline editor pre-filled with the active lyrics, like Metrolist's
/// TextFieldDialog. Saving stores the text as the song's manual lyrics.
struct EditLyricsSheet: View {
    let videoId: String
    let songTitle: String

    @Environment(\.dismiss) private var dismiss
    @State private var text = ""

    var body: some View {
        NavigationStack {
            TextEditor(text: $text)
                .font(.system(size: 14))
                .padding(.horizontal, 8)
                .navigationTitle(songTitle)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Cancel") { dismiss() }
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Save") {
                            Task {
                                await LyricsService.shared.saveCustom(videoId: videoId, rawText: text, providerName: nil)
                            }
                            dismiss()
                        }
                        .disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                }
        }
        .appSheetChrome([.large])
        .task {
            text = await LyricsService.shared.editableText(videoId: videoId)
        }
    }
}

