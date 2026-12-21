import SwiftUI

struct MonthBoard: View {
    let dashboard: Dashboard
    let open: (DayEntry) -> Void
    let openDay: (Date) -> Void
    @Environment(\.dashboardDesign) private var design
    private let inset: CGFloat = 8

    var body: some View {
        GeometryReader { geometry in
            let dates = dashboard.calendar.monthGrid(dashboard.month)
            let byDay = DashboardRules.entriesByDay(dashboard.filteredEvents, days: dates, calendar: dashboard.calendar)
            let height = max(49, (geometry.size.height - 27 - inset) / 6)
            let columns = Array(repeating: GridItem(.flexible(minimum: 0), spacing: 0), count: 7)
            VStack(spacing: 0) {
                LazyVGrid(columns: columns, spacing: 0) {
                    ForEach(Array(dates.prefix(7)), id: \.self) { day in
                        Text(day.formatted(.dateTime.weekday(.short)))
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                            .frame(height: 27)
                    }
                }
                ScrollView {
                    LazyVGrid(columns: columns, spacing: 0) {
                        ForEach(Array(dates.enumerated()), id: \.element) { index, day in
                            cell(day, entries: byDay[day] ?? [], height: height, narrow: geometry.size.width < 560, lastColumn: index % 7 == 6)
                        }
                    }
                }
                .scrollClipDisabled(false)
            }
            .padding([.horizontal, .bottom], inset)
        }
        .dashboardSurface()
    }

    private func cell(_ date: Date, entries: [DayEntry], height: CGFloat, narrow: Bool, lastColumn: Bool) -> some View {
        let today = dashboard.calendar.isDate(date, inSameDayAs: dashboard.today)
        let inMonth = dashboard.calendar.isDate(date, equalTo: dashboard.month, toGranularity: .month)
        let rowHeight = 19 * design.scale
        let availableRows = max(0, Int((height - 31) / rowHeight))
        let shown = entries.count > availableRows ? max(0, availableRows - 1) : availableRows
        return VStack(alignment: .leading, spacing: 2) {
            Button { openDay(date) } label: {
                HStack(spacing: 2) {
                    Text(date.formatted(.dateTime.day()))
                        .font(.system(size: 12 * design.scale, weight: today ? .bold : .medium, design: design.typography))
                        .padding(.horizontal, 4)
                        .background(today ? design.accent.opacity(0.25) : .clear, in: Capsule())
                    Spacer(minLength: 0)
                    if !narrow { DayForecast(dashboard: dashboard, day: date, compact: true) }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(date.formatted(date: .complete, time: .omitted))
            ForEach(entries.prefix(shown)) { entry in
                EntryChip(dashboard: dashboard, entry: entry, open: open)
                    .frame(height: rowHeight - 2)
            }
            if shown < entries.count {
                Button { openDay(date) } label: {
                    Text("+\(entries.count - shown)")
                        .font(.caption2.weight(.semibold))
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(entries.count - shown) more entries")
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, narrow ? 2 : 5)
        .padding(.top, 5)
        .frame(height: height, alignment: .top)
        .opacity(inMonth ? 1 : 0.52)
        .background(today ? design.accent.opacity(0.07) : .clear)
        .gridLine(.top)
        .gridLine(.trailing, visible: !lastColumn)
        .clipped()
    }
}

struct TimelineBoard: View {
    let dashboard: Dashboard
    let start: Date
    let count: Int
    let open: (DayEntry) -> Void
    @Environment(\.dashboardDesign) private var design
    private var step: CGFloat { design.compact ? 42 : 54 }

    var body: some View {
        let dates = (0..<count).map { dashboard.calendar.addDays($0, to: start) }
        let byDay = DashboardRules.entriesByDay(dashboard.filteredEvents, days: dates, calendar: dashboard.calendar)
        let allDay = dates.map { day in (byDay[day] ?? []).filter(\.allDay) }
        VStack(spacing: 6) {
            HStack(alignment: .top, spacing: 0) {
                Color.clear.frame(width: 45, height: 1)
                ForEach(dates, id: \.self) { day in
                    VStack(spacing: 4) {
                        Text(day.formatted(.dateTime.weekday(.abbreviated).day()))
                            .font(.system(size: 12 * design.scale, weight: .semibold, design: design.typography))
                            .lineLimit(1).minimumScaleFactor(0.65)
                        DayForecast(dashboard: dashboard, day: day, compact: false)
                    }.padding(.horizontal, 2).frame(maxWidth: .infinity)
                }
            }.padding(.top, 10)
            allDayStrip(allDay)
            design.line.frame(height: 0.5)
            ScrollViewReader { proxy in
                ScrollView {
                    HStack(alignment: .top, spacing: 0) {
                        VStack(spacing: 0) {
                            ForEach(0..<24, id: \.self) { hour in
                                Text(hourLabel(hour))
                                    .font(.caption2.monospacedDigit()).foregroundStyle(.secondary)
                                    .lineLimit(1).minimumScaleFactor(0.7)
                                    .frame(width: 43, height: step, alignment: .topTrailing)
                                    .padding(.trailing, 2)
                                    .id(hour)
                            }
                        }
                        ForEach(dates, id: \.self) { day in
                            dayTrack(day, entries: (byDay[day] ?? []).filter { !$0.allDay })
                        }
                    }
                }
                .defaultScrollAnchor(.top)
                .onAppear {
                    let hour = dashboard.calendar.component(.hour, from: dashboard.now)
                    proxy.scrollTo(dates.contains(dashboard.today) ? max(0, hour - 1) : 8, anchor: .top)
                }
            }
        }
        .padding([.horizontal, .bottom], 8)
        .dashboardSurface()
    }

    @ViewBuilder private func allDayStrip(_ columns: [[DayEntry]]) -> some View {
        let rows = min(4, columns.map(\.count).max() ?? 0)
        if rows > 0 {
            let rowHeight = 19 * design.scale
            let gap: CGFloat = 4
            HStack(alignment: .top, spacing: 0) {
                Color.clear.frame(width: 45, height: 1)
                ForEach(columns.indices, id: \.self) { index in
                    ScrollView {
                        VStack(spacing: gap) {
                            ForEach(columns[index]) { item in
                                EntryChip(dashboard: dashboard, entry: item, open: open)
                                    .frame(height: rowHeight)
                            }
                        }
                    }
                    .padding(.horizontal, 2)
                    .frame(maxWidth: .infinity)
                }
            }
            .frame(height: CGFloat(rows) * rowHeight + CGFloat(rows - 1) * gap)
        }
    }

    private func hourLabel(_ hour: Int) -> String {
        guard let date = dashboard.calendar.date(bySettingHour: hour, minute: 0, second: 0, of: start) else { return "" }
        return date.formatted(date: .omitted, time: .shortened)
    }

    private func offset(_ date: Date, from day: Date) -> CGFloat {
        if date <= day { return 0 }
        if date >= dashboard.calendar.addDays(1, to: day) { return step * 24 }
        let parts = dashboard.calendar.dateComponents([.hour, .minute], from: date)
        return step * CGFloat((parts.hour ?? 0) * 60 + (parts.minute ?? 0)) / 60
    }

    private func dayTrack(_ day: Date, entries: [DayEntry]) -> some View {
        func span(_ entry: DayEntry) -> (start: Double, end: Double) {
            let startY = offset(entry.start, from: day)
            return (Double(startY), Double(min(step * 24, max(startY + 20, offset(entry.end, from: day)))))
        }
        return GeometryReader { geometry in
            ZStack(alignment: .topLeading) {
                VStack(spacing: 0) {
                    ForEach(0..<24, id: \.self) { _ in
                        design.line.frame(height: 0.5)
                            .frame(height: step, alignment: .top)
                    }
                }
                ForEach(TimelinePlacement.place(entries, bounds: span)) { position in
                    let width = geometry.size.width / CGFloat(position.columns)
                    let bounds = span(position.entry)
                    EntryChip(dashboard: dashboard, entry: position.entry, open: open, expanded: true)
                        .frame(width: max(1, width - 2), height: CGFloat(bounds.end - bounds.start), alignment: .topLeading)
                        .offset(x: CGFloat(position.column) * width + 1, y: CGFloat(bounds.start))
                }
                if dashboard.calendar.isDate(day, inSameDayAs: dashboard.today) {
                    Rectangle().fill(design.now).frame(height: 1.5).offset(y: offset(dashboard.now, from: day))
                        .allowsHitTesting(false).accessibilityHidden(true)
                }
            }
        }
        .frame(height: step * 24)
        .gridLine(.leading)
    }
}

struct ScheduleBoard: View {
    let dashboard: Dashboard
    var days = 45
    /// The Caldash side panel follows the calendar label filters; the standalone Schedule page shows everything.
    var filtered = false
    let open: (DayEntry) -> Void
    @Environment(\.dashboardDesign) private var design

    var body: some View {
        let entries = filtered ? dashboard.filteredEvents : dashboard.events
        let focus = dashboard.focus
        let dates = (0..<days).map { dashboard.calendar.addDays($0, to: focus) }
        let byDay = DashboardRules.entriesByDay(entries, days: dates, calendar: dashboard.calendar)
        ScrollView {
            LazyVStack(alignment: .leading, spacing: design.spacing) {
                ForEach(dates, id: \.self) { day in
                    if let items = byDay[day] {
                        VStack(alignment: .leading, spacing: 5) {
                            HStack {
                                Text(day.formatted(.dateTime.weekday(.wide).month(.abbreviated).day()))
                                    .font(.system(.headline, design: design.typography))
                                    .accessibilityAddTraits(.isHeader)
                                Spacer()
                                DayForecast(dashboard: dashboard, day: day, compact: false)
                            }
                            ForEach(items) { entry in EntryRow(dashboard: dashboard, entry: entry, open: open) }
                        }
                        .padding(12)
                        .dashboardSurface()
                    }
                }
                if byDay.isEmpty {
                    ContentUnavailableView("No upcoming events", systemImage: "calendar")
                }
            }
        }
    }
}

struct PerCalendarBoard: View {
    let dashboard: Dashboard
    let open: (DayEntry) -> Void
    @Environment(\.dashboardDesign) private var design

    var body: some View {
        let sources = dashboard.displaySources
        if sources.isEmpty {
            ContentUnavailableView("No calendars selected", systemImage: "calendar")
        } else {
            let day = dashboard.calendarDay
            let entries = DashboardRules.entriesByDay(dashboard.events, days: [day], calendar: dashboard.calendar)
            let bySource = Dictionary(grouping: entries[day] ?? [], by: \.sourceID)
            GeometryReader { geometry in
                ScrollView(.horizontal) {
                    HStack(alignment: .top, spacing: design.spacing) {
                        ForEach(sources) { source in
                            let events = bySource[source.id] ?? []
                            VStack(alignment: .leading, spacing: 8) {
                                Label(source.title, systemImage: "circle.fill")
                                    .foregroundStyle(design.tint(dashboard.color(for: source.id)))
                                    .font(.system(.headline, design: design.typography))
                                    .accessibilityAddTraits(.isHeader)
                                Divider()
                                ScrollView {
                                    if events.isEmpty { Text("Nothing scheduled").font(.callout).foregroundStyle(.secondary) }
                                    ForEach(events) { EntryRow(dashboard: dashboard, entry: $0, open: open) }
                                }
                            }
                            .padding(12)
                            .frame(width: max(180, (geometry.size.width - CGFloat(sources.count - 1) * design.spacing) / CGFloat(sources.count)))
                            .frame(maxHeight: .infinity)
                            .dashboardSurface()
                        }
                    }
                }
            }
        }
    }
}

struct EntryChip: View {
    let dashboard: Dashboard
    let entry: DayEntry
    let open: (DayEntry) -> Void
    var expanded = false
    @Environment(\.dashboardDesign) private var design

    var body: some View {
        let chip = design.chip(dashboard.color(for: entry.sourceID))
        let shape = RoundedRectangle(cornerRadius: 4)
        Button { open(entry) } label: {
            HStack(spacing: 3) {
                if let task = entry.reminder {
                    Image(systemName: task.completed ? "checkmark.circle.fill" : "circle").foregroundStyle(chip.mark)
                    OverdueMark(dashboard: dashboard, task: task, short: true)
                } else {
                    RoundedRectangle(cornerRadius: 1).fill(chip.mark).frame(width: 2, height: 9)
                }
                Text(entry.title.isEmpty ? String(localized: "Untitled") : entry.title)
                    .strikethrough(entry.reminder?.completed == true)
                    .lineLimit(expanded ? 3 : 1)
                Spacer(minLength: 0)
            }
            .font(.system(size: 10 * design.scale, weight: .medium, design: design.typography))
            .padding(.horizontal, 3)
            .padding(.vertical, 2)
            .frame(maxWidth: .infinity, maxHeight: expanded ? .infinity : nil, alignment: .topLeading)
            .foregroundStyle(chip.text)
            .background(chip.fill, in: shape)
            // Opaque themes back translucent fills with the card, so timeline hour lines don't show through.
            .background(design.theme == .glass ? Color.clear : design.card, in: shape)
            .overlay(shape.strokeBorder(chip.border ?? .clear, lineWidth: 0.75))
            .clipped()
        }
        .buttonStyle(.plain)
    }
}

struct EntryRow: View {
    let dashboard: Dashboard
    let entry: DayEntry
    let open: (DayEntry) -> Void
    @Environment(\.dashboardDesign) private var design

    var body: some View {
        Button { open(entry) } label: {
            HStack(spacing: 8) {
                Capsule()
                    .fill(design.tint(dashboard.color(for: entry.sourceID))).frame(width: 3, height: 29)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 3) {
                    Text(entry.title.isEmpty ? String(localized: "Untitled") : entry.title)
                        .font(.system(size: 14 * design.scale, weight: .medium, design: design.typography))
                        .strikethrough(entry.reminder?.completed == true)
                    Text(dashboard.title(for: entry.sourceID)).font(.caption).foregroundStyle(.secondary)
                }
                Spacer(minLength: 1)
                if let task = entry.reminder {
                    OverdueMark(dashboard: dashboard, task: task)
                } else if entry.allDay {
                    Text("All day").font(.caption).foregroundStyle(.secondary)
                } else {
                    Text(entry.start, style: .time).font(.caption).foregroundStyle(.secondary)
                }
            }
            .padding(.vertical, 4)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

struct DayForecast: View {
    let dashboard: Dashboard
    let day: Date
    let compact: Bool
    var body: some View {
        if dashboard.preferences.weather && dashboard.pro.unlocked,
           let forecast = dashboard.weather.snapshot?.forecast(for: day) {
            WeatherMark(symbol: forecast.symbol, text: forecast.temperatureText(fahrenheit: dashboard.preferences.fahrenheit, compact: compact))
                .font(.caption2)
        }
    }
}

struct WeatherMark: View {
    let symbol: String
    let text: String
    var body: some View {
        HStack(spacing: 3) {
            Image(systemName: symbol).symbolRenderingMode(.multicolor)
            Text(text).monospacedDigit()
        }
        .lineLimit(1)
        .accessibilityElement(children: .combine)
    }
}

private struct GridLine: ViewModifier {
    @Environment(\.dashboardDesign) private var design
    let edge: Alignment
    let visible: Bool
    func body(content: Content) -> some View {
        let vertical = edge == .leading || edge == .trailing
        content.overlay(alignment: edge) {
            if visible {
                design.line.frame(width: vertical ? 0.5 : nil, height: vertical ? nil : 0.5).allowsHitTesting(false)
            }
        }
    }
}

private extension View {
    /// A hairline along one edge. A Divider would lie horizontally inside an overlay and cross the content.
    func gridLine(_ edge: Alignment, visible: Bool = true) -> some View { modifier(GridLine(edge: edge, visible: visible)) }
}
