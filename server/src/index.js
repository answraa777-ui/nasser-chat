import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createChatServer } from './server.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PORT || 3000);
const DATA_DIR = process.env.DATA_DIR || path.resolve(__dirname, '..', 'data');

const { server } = createChatServer({ dataDir: DATA_DIR });

server.listen(PORT, '0.0.0.0', () => {
  console.log(`دردشة ناصر (Nasser Chat Server) running on http://0.0.0.0:${PORT}`);
});
