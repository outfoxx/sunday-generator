import Foundation
import OrdersModels
import SundayCore
import Testing

@Test func validatesDecodedOrder() throws {
  let decoder = JSONDecoder()
  let order = try decoder.decode(Order.self, from: Data(#"{"quantity":4}"#.utf8))
  try order.validate(.request)
  try order.validate(.response)
  #expect(throws: (any Error).self) {
    try decoder.decode(Order.self, from: Data(#"{"quantity":0}"#.utf8))
  }
}

@Test func rejectsQuantityOutsideMultipleOf() throws {
  do {
    _ = try JSONDecoder().decode(Order.self, from: Data(#"{"quantity":3}"#.utf8))
    Issue.record("Decoded an odd order quantity")
  } catch DecodingError.dataCorrupted(let context) {
    let error = try #require(context.underlyingError as? ModelValidationError)
    #expect(error.diagnostics == [.init(path: [.property("quantity")], reason: .multipleOf)])
  }
}

@Test func preservesPatchIntent() throws {
  for wire in ["{}", #"{"note":null}"#, #"{"note":"ship"}"#] {
    let patch = try JSONDecoder().decode(OrderPatch.self, from: Data(wire.utf8))
    let encoded = try JSONEncoder().encode(patch)
    let actual = try JSONSerialization.jsonObject(with: encoded) as? NSDictionary
    let expected = try JSONSerialization.jsonObject(with: Data(wire.utf8)) as? NSDictionary
    #expect(actual == expected)
  }
}

@Test func decodesDeclaredProblem() throws {
  let wire = #"{"type":"https://example.org/problems/missing-order","title":"Missing order","status":404}"#
  let problem: any Problem = try JSONDecoder().decode(MissingOrderProblem.self, from: Data(wire.utf8))
  #expect(problem.status == 404)
  #expect(problem.type == "https://example.org/problems/missing-order")
}

@Test func roundTripsDiscriminator() throws {
  let data = Data(#"{"quantity":2,"fulfillment":{"kind":"pickup","store":"north"}}"#.utf8)
  let order = try JSONDecoder().decode(Order.self, from: data)
  try order.validate(.request)
  let encoded = try JSONEncoder().encode(order)
  let object = try JSONSerialization.jsonObject(with: encoded) as? [String: Any]
  #expect(object?["fulfillment"] as? [String: String] == ["kind": "pickup", "store": "north"])
}

@Test func usesCompositeIdentityForSharedUploadReceipt() throws {
  func identity<Model: Identifiable & Sendable>(_ model: Model) -> Model.ID where Model.ID: Sendable {
    model.id
  }

  let wire = Data(#"{"size":42,"checksum":"abc"}"#.utf8)
  let receipt = try JSONDecoder().decode(UploadReceipt.self, from: wire)
  let id: UploadReceipt.Id = identity(receipt)
  #expect(id == .init(checksum: "abc", size: 42, uploadTag: nil))
  #expect(id.description == "abc/42/untagged")
  #expect(id != identity(receipt.withSize(size: 43)))

  let tagged = identity(receipt.withUploadTag(uploadTag: "untagged"))
  #expect(tagged.description == id.description)
  #expect(Set([id, tagged]).count == 2)

  let encoded = try JSONEncoder().encode(receipt)
  #expect(try JSONSerialization.jsonObject(with: encoded) as? NSDictionary ==
            JSONSerialization.jsonObject(with: wire) as? NSDictionary)
}
