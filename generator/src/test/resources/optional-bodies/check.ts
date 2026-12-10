import {BinaryEncoder, FetchTransport, MediaType, MediaTypeEncoders} from '@outfoxx/sunday';
import {createOptionalAPI} from './optional-api.js';
const client = createOptionalAPI(new FetchTransport('https://example.com'));
const captured = {body: ""};
globalThis.fetch = async (input, init) => { captured.body = await new Request(input, init).text(); return new Response(null, {status: 204}); };
await client.optionalPost().execute();
if (captured.body.length !== 0) throw new Error('Omitted body sent an entity');
await client.defaultPost().execute();
if (captured.body.length !== 0) throw new Error('Default optional body sent an entity');
await client.optionalPost({target: 'ok'}).execute();
if (!String(captured.body).includes('ok')) throw new Error('Supplied body missing');
await client.requiredPost({}).execute();
if (captured.body.length === 0) throw new Error('Required body missing');

const pdf = MediaType.from('application/pdf');
const bytes = new Uint8Array([1, 2, 3]);
const fallback = client.createUpload(bytes.buffer);
if (String(fallback.spec.request.contentTypes) !== String([pdf, MediaType.OctetStream])) throw new Error('Expected PDF first');
const request = await fallback.transportRequest();
if (request.headers.get('content-type') !== MediaType.OctetStream.value) throw new Error('Expected octet-stream fallback');
if (new Uint8Array(await request.arrayBuffer()).toString() !== bytes.toString()) throw new Error('Fallback upload bytes changed');

const encoders = new MediaTypeEncoders.Builder().addDefaults().add(pdf, BinaryEncoder.default).build();
const transport = new FetchTransport('https://example.com', {mediaTypeEncoders: encoders});
const cases: [MediaType[], MediaType[]][] = [
  [[], [pdf, MediaType.OctetStream]],
  [[MediaType.JSON], [pdf, MediaType.OctetStream]],
  [[MediaType.OctetStream], [MediaType.OctetStream, pdf]],
  [[MediaType.JSON, MediaType.from('application/octet-stream'), pdf, pdf], [MediaType.OctetStream, pdf]],
];
for (const [defaultContentTypes, expected] of cases) {
  const uploads = createOptionalAPI(transport, {defaultContentTypes});
  const operation = uploads.createUpload(bytes.buffer);
  const actual = operation.spec.request.contentTypes;
  if (String(actual) !== String(expected)) throw new Error('Expected ' + expected + ', got ' + actual);
  const request = await operation.transportRequest();
  if (request.headers.get('content-type') !== expected[0].value) throw new Error('Unexpected upload content type');
  if (new Uint8Array(await request.arrayBuffer()).toString() !== bytes.toString()) throw new Error('Upload bytes changed');
}
