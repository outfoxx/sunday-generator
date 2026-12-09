import Foundation
import Hummingbird
import HummingbirdTesting
import SundayGenTest
import Testing

private struct Forms: APIDelegate {
  func submitForm(body: Details) -> Details { body }

  func submitParts(body: Upload) -> String {
    [body.file.base64EncodedString(), body.label.joined(separator: ","), String(body.count),
     String(body.active), String(body.details.count), body.details.labels.joined(separator: ",")].joined(separator: "|")
  }
}

@Test func decodesFormAndMultipartFields() async throws {
  let router = Router()
  API.register(on: router, delegate: Forms())
  try await Application(router: router).test(.router) { client in
    let form = try await client.execute(
      uri: "/form", method: .post, headers: [.contentType: "application/x-www-form-urlencoded"],
      body: .init(string: "active=true&count=7&labels%5B0%5D=red&labels%5B1%5D=blue+sky")
    )
    #expect(form.status == .ok)
    let details = try JSONDecoder().decode(Details.self, from: Data(form.body.readableBytesView))
    #expect(details.active && details.count == 7 && details.labels == ["red", "blue sky"])

    var parts = ByteBuffer()
    func appendPart(_ name: String, _ bytes: [UInt8], type: String = "text/plain") {
      parts.writeString("--parts\r\nContent-Disposition: form-data; name=\"\(name)\"\r\nContent-Type: \(type)\r\n\r\n")
      parts.writeBytes(bytes)
      parts.writeString("\r\n")
    }
    appendPart("file", [0, 255], type: "application/octet-stream")
    appendPart("details", Array(#"{"active":true,"count":9,"labels":["nested"]}"#.utf8), type: "application/vnd.details+json")
    for label in ["red", "blue"] { appendPart("label", Array(label.utf8)) }
    appendPart("count", Array("17".utf8))
    appendPart("active", Array("false".utf8))
    parts.writeString("--parts--\r\n")
    let upload = try await client.execute(uri: "/multipart", method: .post,
      headers: [.contentType: "multipart/form-data; boundary=parts"], body: parts)
    #expect(upload.status == .ok)
    #expect(String(buffer: upload.body) == "AP8=|red,blue|17|false|9|nested")
  }
}
