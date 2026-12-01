// Runs the API on Node without Cloudflare tooling: `npm run dev:node`
// Reads FOOTBALL_DATA_TOKEN from the environment (sample data if unset). Port: PORT or 8787.
import { createServer } from "node:http";
import { handle } from "../src/index.ts";

const port = Number(process.env.PORT ?? 8787);

createServer(async (req, res) => {
  try {
    const url = `http://${req.headers.host ?? `localhost:${port}`}${req.url}`;
    const response = await handle(new Request(url, { method: req.method }), {
      FOOTBALL_DATA_TOKEN: process.env.FOOTBALL_DATA_TOKEN,
    });
    res.writeHead(response.status, Object.fromEntries(response.headers));
    res.end(Buffer.from(await response.arrayBuffer()));
  } catch (err) {
    console.error(err);
    res.writeHead(500).end();
  }
}).listen(port, "0.0.0.0", () => {
  console.log(`Matchday Tracker API on http://localhost:${port} (${process.env.FOOTBALL_DATA_TOKEN ? "live data" : "sample data"})`);
});
