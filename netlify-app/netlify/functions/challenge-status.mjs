import { getStore } from '@netlify/blobs';

export default async (req) => {
  if (req.method !== 'GET') return new Response('Method not allowed', { status: 405 });
  const id = new URL(req.url).searchParams.get('id');
  if (!id) return Response.json({ error: 'Missing id' }, { status: 400 });
  const store = getStore({ name: 'sgr-auth-challenges', consistency: 'strong' });
  const record = await store.get(id, { type: 'json', consistency: 'strong' });
  if (!record) return Response.json({ error: 'Challenge not found' }, { status: 404 });
  return Response.json(record, { headers: { 'cache-control': 'no-store' } });
};
