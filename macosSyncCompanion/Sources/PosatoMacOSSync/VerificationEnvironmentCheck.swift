#if POSATO_VERIFICATION
  import Foundation

  extension VerificationHandler {
    /// Found when this companion runs in the Development environment with a
    /// Development signature for the signed-in account of the request's
    /// binding; the refusals of zone deletion otherwise. It reads nothing.
    static func environmentCheck(
      _ request: SyncMessage,
      dependencies: VerificationDependencies
    ) -> SyncMessage {
      let started = DispatchTime.now()
      if let refusal = refusal(request, dependencies: dependencies) {
        return respond(request, refusal)
      }
      guard let binding = CloudRequestCodec.bindingOnly(request.payload) else {
        return respond(request, .integrityFailure)
      }
      switch RequestSupport.preflight(
        request,
        expected: binding,
        started: started,
        accounts: dependencies.accounts
      ) {
      case .proceed:
        return respond(request, .found)
      case .respond(let message):
        return respond(message, message.outcome ?? .unknownOutcome)
      }
    }
  }
#endif
