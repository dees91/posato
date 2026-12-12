import Foundation

enum BoundedProxyRoute: Equatable {
  case blockedHTTP
  /// A blocked cleartext request for a website with a next opening in the request (TARGETS-013).
  case blockedHTTPOpens(hour: Int, minute: Int)
  case blockedConnect
  case localBlockedPage
  /// `GET /blocked/opens/HHMM` on the listener's own authority (ADR 0005 window page amendment).
  case localOpensPage(hour: Int, minute: Int)
  /// A blocked cleartext request for a website with a daily limit: minutes left, or 0 when used up (TARGETS-015).
  case blockedHTTPBudget(minutes: Int)
  /// `GET /blocked/left/N` or `GET /blocked/used` on the listener's own authority (ADR 0005 daily limit amendment).
  case localBudgetPage(minutes: Int)
  case tunnel(host: String, port: UInt16, initialData: Data)
  case forward(host: String, port: UInt16, initialData: Data)
  /// A relay to one of the three exact loopback hosts on any port but the listener's own (ADR 0005, MACOS-024),
  /// connecting only to the literal addresses in order.
  case loopbackTunnel(addresses: [String], port: UInt16, initialData: Data)
  case loopbackForward(addresses: [String], port: UInt16, initialData: Data)
}

enum BoundedProxyRequestFraming: Equatable {
  case connect
  case fixedLength(Int)
}

enum BoundedProxyRequestParser {
  static let maximumRequestLength = 65_536
  static let headerTerminator = Data([13, 10, 13, 10])
  static let forwardedMethods = [
    "DELETE", "GET", "HEAD", "OPTIONS", "PATCH", "POST", "PUT",
  ]

  struct ParsedHeader {
    let headerEnd: Int
    let parts: [String]
    let headers: [String]
  }

  static func parseHeader(_ requestData: Data) -> ParsedHeader? {
    guard let headerEnd = requestData.range(of: headerTerminator)?.upperBound,
      headerEnd <= maximumRequestLength,
      let header = String(bytes: requestData[..<headerEnd], encoding: .utf8)
    else {
      return nil
    }
    let lines = header.components(separatedBy: "\r\n")
    guard let requestLine = lines.first else {
      return nil
    }
    let parts = requestLine.split(separator: " ", maxSplits: 2).map(String.init)
    guard parts.count == 3, parts[2] == "HTTP/1.1" || parts[2] == "HTTP/1.0" else {
      return nil
    }
    let headers = Array(lines.dropFirst().dropLast(2))
    guard headers.allSatisfy({ $0.contains(":") }) else {
      return nil
    }
    return ParsedHeader(headerEnd: headerEnd, parts: parts, headers: headers)
  }

  static func values(for headerName: String, in lines: [String]) -> [String] {
    lines.compactMap { line in
      let parts = line.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
      guard parts.count == 2,
        parts[0].trimmingCharacters(in: .whitespaces).caseInsensitiveCompare(headerName)
          == .orderedSame
      else {
        return nil
      }
      return parts[1].trimmingCharacters(in: .whitespaces)
    }
  }

  static func forwardedRequest(
    method: String,
    target: String,
    parsed: ParsedHeader,
    destination: (host: String, port: UInt16),
    body: Data
  ) -> Data {
    guard let components = URLComponents(string: target) else {
      return Data()
    }
    var originTarget = components.percentEncodedPath
    if originTarget.isEmpty {
      originTarget = "/"
    }
    if let query = components.percentEncodedQuery {
      originTarget += "?\(query)"
    }
    let filteredHeaders = parsed.headers.filter { line in
      guard let name = line.split(separator: ":", maxSplits: 1).first else {
        return false
      }
      return ![
        "host", "connection", "expect", "proxy-authorization", "proxy-connection",
        "content-length", "keep-alive", "te", "trailer", "upgrade",
      ].contains(name.lowercased())
    }
    var forwardedLines = ["\(method) \(originTarget) \(parsed.parts[2])"]
    let formattedHost = BoundedProxyAuthority.formattedAuthority(
      host: destination.host,
      port: destination.port,
      defaultPort: 80
    )
    forwardedLines.append("Host: \(formattedHost)")
    forwardedLines.append(contentsOf: filteredHeaders)
    if !body.isEmpty || !values(for: "Content-Length", in: parsed.headers).isEmpty {
      forwardedLines.append("Content-Length: \(body.count)")
    }
    forwardedLines.append("Connection: close")
    var forwarded = Data((forwardedLines.joined(separator: "\r\n") + "\r\n\r\n").utf8)
    forwarded.append(body)
    return forwarded
  }
}
