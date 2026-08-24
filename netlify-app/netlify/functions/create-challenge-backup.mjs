import { getStore } from '@netlify/blobs';
import { randomUUID } from 'node:crypto';

export default async (req) => {
  if (req.method !== 'POST') return new Response('Method not allowed', { status: 405 });
  const body = await req.json().catch(() => ({}));
  const id = randomUUID().split('-')[0].toUpperCase();
  const record = {
    id,
    application: body.application || 'GitHub',
    status: 'pending',
    createdAt: new Date().toISOString()
  };
  const store = getStore({ name: 'sgr-auth-challenges', consistency: 'strong' });
  await store.setJSON(id, record);
  return Response.json(record, { headers: { 'cache-control': 'no-store' } });
};
