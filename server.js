require('dotenv').config();
const express = require('express');
const path = require('path');
const { MongoClient, ObjectId } = require('mongodb');

const PORT = process.env.PORT || 3000;
const DB_NAME = process.env.DB_NAME || 'mayer_hisab';
const COLLECTION = process.env.COLLECTION || 'taka_deya';

if (!process.env.MONGODB_URI) {
  console.error('MONGODB_URI is missing. Put it in .env or the host\'s environment variables.');
  process.exit(1);
}

const client = new MongoClient(process.env.MONGODB_URI);
let entries;

const app = express();
app.use(express.json());
app.use(express.static(path.join(__dirname, 'public')));

// List all entries, newest first
app.get('/api/entries', async (req, res) => {
  try {
    const list = await entries.find().sort({ createdAt: -1 }).limit(1000).toArray();
    res.json(list);
  } catch (e) {
    console.error(e);
    res.status(500).json({ error: 'লোড করা যায়নি' });
  }
});

// Add one entry
app.post('/api/entries', async (req, res) => {
  const date = String(req.body.date || '').trim().slice(0, 100);
  const name = String(req.body.name || '').trim().slice(0, 200);
  const amountText = String(req.body.amountText || '').trim().slice(0, 100);
  const amount = Number.isFinite(req.body.amount) ? req.body.amount : null;

  if (!name || !amountText) {
    return res.status(400).json({ error: 'নাম আর টাকার পরিমাণ দিন' });
  }

  const doc = { date, name, amount, amountText, createdAt: new Date() };
  try {
    const r = await entries.insertOne(doc);
    res.status(201).json({ ...doc, _id: r.insertedId });
  } catch (e) {
    console.error(e);
    res.status(500).json({ error: 'সেভ করা যায়নি' });
  }
});

// Delete one entry (for mistakes)
app.delete('/api/entries/:id', async (req, res) => {
  if (!ObjectId.isValid(req.params.id)) return res.status(400).json({ error: 'ভুল আইডি' });
  try {
    await entries.deleteOne({ _id: new ObjectId(req.params.id) });
    res.json({ ok: true });
  } catch (e) {
    console.error(e);
    res.status(500).json({ error: 'মুছা যায়নি' });
  }
});

(async () => {
  await client.connect();
  entries = client.db(DB_NAME).collection(COLLECTION);
  await entries.createIndex({ createdAt: -1 });
  app.listen(PORT, () => console.log(`Running on http://localhost:${PORT}  (db: ${DB_NAME}.${COLLECTION})`));
})().catch((e) => {
  console.error('Could not connect to MongoDB:', e.message);
  process.exit(1);
});
