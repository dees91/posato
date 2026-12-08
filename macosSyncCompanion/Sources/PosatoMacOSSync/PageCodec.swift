import Foundation

/// One bundle record of an applying change page.
struct PageBundle: Equatable, Sendable {
  var identifier: Data
  var bundle: Data
}

struct ChangePageFields: Equatable, Sendable {
  var moreComing: Bool
  var cursor: Data
  var bundles: [PageBundle]
}

/// The applying page frame: more flag, cursor length and bytes, a one-byte
/// bundle count (at most `applyingResultsLimit`), then each bundle as its
/// identifier, length, and bytes. Pages of zero or one bundle keep the frame
/// the single-bundle page used, so a maximum cursor with a maximum bundle
/// still fits `maximumResponsePayloadBytes`.
enum PageCodec {
  static let headerBytes = 1 + 4 + 1
  static let entryOverheadBytes = SyncLimits.bundleIdentifierBytes + 4

  static func encode(_ page: ChangePageFields) -> Data? {
    guard page.cursor.count <= SyncLimits.cursorBytes,
      page.bundles.count <= SyncLimits.applyingResultsLimit
    else {
      return nil
    }
    var encoded = Data()
    encoded.append(page.moreComing ? 1 : 0)
    encoded.appendBigEndian(UInt32(page.cursor.count))
    encoded.append(page.cursor)
    encoded.append(UInt8(page.bundles.count))
    for entry in page.bundles {
      guard entry.identifier.count == SyncLimits.bundleIdentifierBytes,
        !entry.bundle.isEmpty,
        entry.bundle.count <= SyncLimits.bundleBytes
      else {
        return nil
      }
      encoded.append(entry.identifier)
      encoded.appendBigEndian(UInt32(entry.bundle.count))
      encoded.append(entry.bundle)
    }
    guard encoded.count <= SyncLimits.maximumResponsePayloadBytes else {
      return nil
    }
    return encoded
  }

  /// Whether a bundle payload is a checkpoint chunk (magic `PSC1`, ADR 0007
  /// checkpoint amendment). Every reader skips chunks in the feed, so an
  /// applying page leaves them out and its frame does not count them.
  static func isCheckpointChunk(_ payload: Data) -> Bool {
    return payload.starts(with: checkpointMagic)
  }

  private static let checkpointMagic = Data("PSC1".utf8)

  /// The encoded size of a page with this cursor and these bundle sizes.
  static func encodedBytes(cursorBytes: Int, bundleBytes: [Int]) -> Int {
    return headerBytes + cursorBytes + bundleBytes.reduce(0) { $0 + entryOverheadBytes + $1 }
  }

  /// Nil when every record's bundle fits one response frame with a cursor of
  /// `cursorBytes`; otherwise the count of leading records that fit, at least
  /// one. Callers pass the largest cursor, so a refetch that returns a longer
  /// token than the first fetch still fits.
  static func fittingRecords(_ records: [RawRecord], cursorBytes: Int) -> Int? {
    var sizes: [Int] = []
    for (index, record) in records.enumerated() {
      let payload = record.fields[CloudNames.bundlePayloadField] ?? Data()
      if record.type != CloudNames.anchorType && !isCheckpointChunk(payload) {
        sizes.append(payload.count)
      }
      let encoded = encodedBytes(cursorBytes: cursorBytes, bundleBytes: sizes)
      if encoded > SyncLimits.maximumResponsePayloadBytes {
        return max(1, index)
      }
    }
    return nil
  }

  static func decode(_ encoded: Data) -> ChangePageFields? {
    var cursor = PageCursor(data: encoded)
    guard let moreByte = cursor.readByte(), moreByte <= 1,
      let cursorLength = cursor.readLength(limit: SyncLimits.cursorBytes),
      let token = cursor.readData(count: cursorLength),
      let count = cursor.readByte(), Int(count) <= SyncLimits.applyingResultsLimit
    else {
      return nil
    }
    var bundles: [PageBundle] = []
    for _ in 0..<Int(count) {
      guard let identifier = cursor.readData(count: SyncLimits.bundleIdentifierBytes),
        let bundleLength = cursor.readLength(limit: SyncLimits.bundleBytes),
        bundleLength > 0,
        let bundle = cursor.readData(count: bundleLength)
      else {
        return nil
      }
      bundles.append(PageBundle(identifier: identifier, bundle: bundle))
    }
    guard cursor.isDrained else {
      return nil
    }
    return ChangePageFields(moreComing: moreByte == 1, cursor: token, bundles: bundles)
  }
}

private struct PageCursor {
  let data: Data
  var offset = 0

  init(data: Data) {
    self.data = Data(data)
  }

  var isDrained: Bool {
    return offset == data.count
  }

  mutating func readByte() -> UInt8? {
    guard offset < data.count else {
      return nil
    }
    defer { offset += 1 }
    return data[offset]
  }

  mutating func readLength(limit: Int) -> Int? {
    guard data.count - offset >= 4 else {
      return nil
    }
    let value = data.subdata(in: offset..<(offset + 4)).reduce(UInt32(0)) { partial, byte in
      (partial << 8) | UInt32(byte)
    }
    offset += 4
    guard value <= limit else {
      return nil
    }
    return Int(value)
  }

  mutating func readData(count: Int) -> Data? {
    guard count >= 0, data.count - offset >= count else {
      return nil
    }
    defer { offset += count }
    return data.subdata(in: offset..<(offset + count))
  }
}
