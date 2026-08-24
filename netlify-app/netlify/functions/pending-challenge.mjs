import { getStore } from '@netlify/blobs';

export default async (req) => {
  if (req.method !== 'GET') {
    return new Response('Method not allowed', { status: 405 });
  }

  const store = getStore({
    name: 'sgr-auth-challenges',
    consistency: 'strong'
  });

  const { blobs } = await store.list();

  const pending = [];

  for (const blob of blobs) {
    const record = await store.get(blob.key, {
      type: 'json',
      consistency: 'strong'
    });

    if (record && record.status === 'pending') {
      pending.push(record);
    }
  }

  pending.sort(
    (a, b) => new Date(b.createdAt) - new Date(a.createdAt)
  );

  if (pending.length === 0) {
    return Response.json(
      { status: 'none' },
      { headers: { 'cache-control': 'no-store' } }
    );
  }

  return Response.json(
    pending[0],
    { headers: { 'cache-control': 'no-store' } }
  );
};