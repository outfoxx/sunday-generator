package example

import com.sun.net.httpserver.HttpServer
import io.outfoxx.sunday.MediaType
import io.outfoxx.sunday.URITemplate
import io.outfoxx.sunday.jdk.JdkTransport
import io.outfoxx.sunday.mediatypes.codecs.BinaryEncoder
import io.outfoxx.sunday.mediatypes.codecs.MediaTypeEncoders
import io.outfoxx.sunday.problems.SundayHttpProblem
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress

/** Exercises omission through the actual HTTP transport. */
object OptionalCheck {
  @JvmStatic
  fun verify() = runBlocking {
    var received = byteArrayOf()
    var contentType: String? = null
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/") { exchange ->
      received = exchange.requestBody.readBytes()
      contentType = exchange.requestHeaders.getFirst("Content-Type")
      exchange.sendResponseHeaders(204, -1)
      exchange.close()
    }
    server.start()
    try {
      val pdf = MediaType.from("application/pdf")
      val baseUri = URITemplate("http://127.0.0.1:${server.address.port}")
      val bytes = byteArrayOf(1, 2, 3)
      JdkTransport(baseUri, SundayHttpProblem.Factory).use { transport ->
        val client = OptionalAPI(transport)
        client.optionalPost().execute()
        check(received.isEmpty())
        client.defaultPost().execute()
        check(received.isEmpty())
        client.optionalPost(Input(target = "ok")).execute()
        check(received.decodeToString().contains("ok"))
        client.requiredPost(Input()).execute()
        check(received.isNotEmpty())
        val fallback = client.createUpload(bytes)
        check(fallback.spec.contentTypes == listOf(pdf, MediaType.OctetStream))
        fallback.execute()
        check(contentType == MediaType.OctetStream.toString())
        check(received.contentEquals(bytes))
      }
      val encoders = MediaTypeEncoders.Builder().registerDefaults().register(BinaryEncoder.default, pdf).build()
      JdkTransport(baseUri, SundayHttpProblem.Factory, mediaTypeEncoders = encoders).use { transport ->
        for ((defaults, expected) in listOf(
          emptyList<MediaType>() to listOf(pdf, MediaType.OctetStream),
          listOf(MediaType.JSON) to listOf(pdf, MediaType.OctetStream),
          listOf(MediaType.OctetStream) to listOf(MediaType.OctetStream, pdf),
          listOf(MediaType.JSON, MediaType.OctetStream, pdf, MediaType.OctetStream) to listOf(MediaType.OctetStream, pdf),
        )) {
          val operation = OptionalAPI(transport, defaultContentTypes = defaults).createUpload(bytes)
          check(operation.spec.contentTypes == expected) { "Expected $expected, got ${operation.spec.contentTypes}" }
          operation.execute()
          check(contentType == expected.first().toString())
          check(received.contentEquals(bytes))
        }
      }
    } finally {
      server.stop(0)
    }
  }
}
