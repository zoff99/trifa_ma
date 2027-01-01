CREATE TABLE IF NOT EXISTS "MessageReaction" (
  "id" INTEGER,
  "tox_friendpubkey" TEXT,
  "direction" INTEGER,
  "message_id_hash" TEXT,
  "msg_id_hash" TEXT,
  "ts_sec" INTEGER,
  "ts_ms" INTEGER,
  "rcvd_timestamp" INTEGER,
  "emoji" TEXT,
  "raw_msgv2_bytes" TEXT,
  "read" BOOLEAN,
  "msg_at_relay" BOOLEAN,
  PRIMARY KEY("id" AUTOINCREMENT)
);
