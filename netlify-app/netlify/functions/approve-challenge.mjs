import { getStore } from '@netlify/blobs';

export default async (req) => {
  if (req.method !== 'POST') return new Response('Method not allowed', { status: 405 });
  const body = await req.json().catch(() => ({}));
  const id = String(body.id || '').trim().toUpperCase();
  const decision = body.decision === 'denied' ? 'denied' : 'approved';
  if (!id) return Response.json({ error: 'Missing id' }, { status: 400 });

  const store = getStore({ name: 'sgr-auth-challenges', consistency: 'strong' });
  const record = await store.get(id, { type: 'json', consistency: 'strong' });
  if (!record) return Response.json({ error: 'Challenge not found' }, { status: 404 });

  const updated = { ...record, status: decision, decidedAt: new Date().toISOString() };
  await store.setJSON(id, updated);
  return Response.json(updated, { headers: { 'cache-control': 'no-store' } });
};
