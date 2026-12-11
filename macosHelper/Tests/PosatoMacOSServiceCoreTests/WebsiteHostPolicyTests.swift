import Testing

@testable import PosatoMacOSHelper

// Shared with ExactDomainPolicyTest and IosEnforcementTests: host → counterpart.
private let wwwCounterpartVector: [(String, String)] = [
  ("example.com", "www.example.com"),
  ("www.example.com", "example.com"),
  ("news.example.com", "www.news.example.com"),
  ("www.news.example.com", "news.example.com"),
  ("www.www.example.com", "www.example.com"),
  ("xn--bcher-kva.example", "www.xn--bcher-kva.example"),
]

@Test func givenTheSharedWwwVectorWhenEitherIsListedThenEachCoversTheOther() {
  for (host, counterpart) in wwwCounterpartVector {
    #expect(WebsiteHostPolicy.matches(host: counterpart, selectedHosts: [host]))
    #expect(WebsiteHostPolicy.matches(host: host, selectedHosts: [counterpart]))
  }
}

// TARGETS-014 (ADR 0005 amendment): a listed host and its `www` name are one website, which also covers every name
// below it; labels compare whole.
@Test func givenAListedHostWhenComparedThenItsWwwNameAndEverySubdomainMatch() {
  let selected: Set<String> = ["example.com"]

  #expect(WebsiteHostPolicy.matches(host: "example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "EXAMPLE.COM", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "example.com.", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "www.example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "WWW.EXAMPLE.COM.", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "mail.example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "a.b.example.com.", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "www.www.example.com", selectedHosts: selected))
}

@Test func givenAListedHostWhenASiblingSharesItsTextThenItDoesNotMatch() {
  let selected: Set<String> = ["example.com"]

  #expect(!WebsiteHostPolicy.matches(host: "example.org", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "badexample.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "mail.badexample.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "example.com.invalid", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "example.com.evil.net", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "example.com..", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "com", selectedHosts: selected))
}

@Test func givenAListedWwwNameWhenComparedThenTheWholeWebsiteMatches() {
  let selected: Set<String> = ["www.example.com"]

  #expect(WebsiteHostPolicy.matches(host: "www.example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "news.example.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "badexample.com", selectedHosts: selected))
}

@Test func givenAListedSubdomainWhenComparedThenItsParentAndSiblingsDoNotMatch() {
  let selected: Set<String> = ["music.example.com"]

  #expect(WebsiteHostPolicy.matches(host: "music.example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "www.music.example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "eu.music.example.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "example.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "www.example.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "video.example.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "mymusic.example.com", selectedHosts: selected))
}

@Test func givenADoubledWwwNameWhenComparedThenOnlyOneWwwLabelIsDropped() {
  let selected: Set<String> = ["www.www.example.com"]

  #expect(WebsiteHostPolicy.matches(host: "www.www.example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "www.example.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "a.www.example.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "example.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "mail.example.com", selectedHosts: selected))
}

@Test func givenWwwComWhenComparedThenItKeepsItsWwwLabel() {
  let selected: Set<String> = ["www.com"]

  #expect(WebsiteHostPolicy.matches(host: "www.com", selectedHosts: selected))
  #expect(WebsiteHostPolicy.matches(host: "a.www.com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "com", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "example.com", selectedHosts: selected))
}

@Test func givenAListedALabelOrPublicSuffixWhenComparedThenNamesBelowItMatch() {
  #expect(
    WebsiteHostPolicy.matches(
      host: "shop.xn--bcher-kva.example", selectedHosts: ["xn--bcher-kva.example"]))
  #expect(
    !WebsiteHostPolicy.matches(host: "xn--bcher-kva.example", selectedHosts: ["bcher-kva.example"]))
  // What the person typed is what is covered: a listed public suffix covers every site below it.
  #expect(WebsiteHostPolicy.matches(host: "shop.co.uk", selectedHosts: ["www.co.uk"]))
}

@Test func givenIPLiteralWhenComparedThenItNeverMatchesAnExactDomain() {
  let selected: Set<String> = ["example.com", "127.0.0.1"]

  #expect(!WebsiteHostPolicy.matches(host: "127.0.0.1", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "::1", selectedHosts: selected))
  #expect(!WebsiteHostPolicy.matches(host: "192.0.2.1", selectedHosts: ["192.0.2.1"]))
}
