"""
Idempotent local-to-MongoDB-Atlas setup and migration script for Tomato Live.

Usage:
    Set MONGODB_URI in your shell environment (or inside TomatoLive/.env), then run:
        python TomatoLive/scripts/migrate_local_to_atlas.py

Safety guarantees:
- Never prints credentials or full connection strings.
- Refuses placeholder URIs or localhost targets for Atlas.
- Never deletes local MongoDB data.
- Never overwrites existing Atlas documents (skips duplicate _id conflicts).
- Marks stale rider_locations (> 60s old) as online=False during migration.
- Verifies replica-set transaction support directly on Atlas.
"""

from datetime import datetime, timezone
import os
from pathlib import Path
import sys

import pymongo
from pymongo.errors import DuplicateKeyError

LOCAL_URI = "mongodb://localhost:27017/"
DB_NAME = "tomato_live"
RIDER_OFFLINE_SECONDS = 60

COLLECTIONS = [
    "counters",
    "users",
    "orders",
    "rider_locations",
    "rider_offers",
    "rider_assignments",
    "dispatch_jobs",
    "payments",
    "payment_webhook_events",
    "idempotency_records",
    "menu_items",
]


def load_atlas_uri() -> str:
    uri = os.environ.get("MONGODB_URI", "").strip()
    if not uri:
        env_path = Path(__file__).resolve().parents[1] / ".env"
        if env_path.exists():
            for line in env_path.read_text(encoding="utf-8").splitlines():
                stripped = line.strip()
                if stripped.startswith("MONGODB_URI="):
                    uri = stripped.split("=", 1)[1].strip().strip('"').strip("'")
                    break
    if not uri:
        print("ERROR: MONGODB_URI is not set in environment or TomatoLive/.env.", file=sys.stderr)
        sys.exit(1)
    if "<DB_USERNAME>" in uri or "<DB_PASSWORD>" in uri or "<username>" in uri or "<password>" in uri:
        print("ERROR: MONGODB_URI still contains placeholder credentials.", file=sys.stderr)
        sys.exit(1)
    if "localhost" in uri or "127.0.0.1" in uri:
        print("ERROR: Refusing to migrate into localhost. Provide a MongoDB Atlas URI.", file=sys.stderr)
        sys.exit(1)
    return uri


def ensure_collections_and_indexes(atlas_db):
    existing = set(atlas_db.list_collection_names())
    created = []
    for name in COLLECTIONS:
        if name not in existing:
            atlas_db.create_collection(name)
            created.append(name)

    # Create / ensure exact indexes matching Spring Data models and MongoConfig.
    atlas_db.users.create_index("email", unique=True, name="email")
    atlas_db.users.create_index("role", name="role")

    atlas_db.orders.create_index("customerId", name="customerId")
    atlas_db.orders.create_index("restaurantId", name="restaurantId")
    atlas_db.orders.create_index("riderId", name="riderId")
    atlas_db.orders.create_index("status", name="status")
    atlas_db.orders.create_index("createdAt", name="createdAt")

    atlas_db.rider_locations.create_index([("location", pymongo.GEOSPHERE)], name="location")
    atlas_db.rider_locations.create_index("updatedAt", name="updatedAt")

    atlas_db.rider_offers.create_index(
        [("orderId", pymongo.ASCENDING), ("riderId", pymongo.ASCENDING)],
        unique=True,
        name="idx_unique_order_rider_offer",
    )
    atlas_db.rider_offers.create_index(
        [("riderId", pymongo.ASCENDING), ("status", pymongo.ASCENDING), ("expiresAt", pymongo.ASCENDING)],
        name="idx_rider_status_expires",
    )
    atlas_db.rider_offers.create_index("expiresAt", name="expiresAt")

    atlas_db.rider_assignments.create_index(
        [("orderId", pymongo.ASCENDING)],
        unique=True,
        name="idx_unique_active_order_assignment",
        partialFilterExpression={"active": True},
    )
    atlas_db.rider_assignments.create_index("riderId", name="riderId")

    atlas_db.dispatch_jobs.create_index("orderId", unique=True, name="orderId")
    atlas_db.dispatch_jobs.create_index(
        [("status", pymongo.ASCENDING), ("nextRunAt", pymongo.ASCENDING)],
        name="idx_dispatch_status_next_run",
    )

    atlas_db.payments.create_index("orderId", unique=True, name="orderId")
    atlas_db.payment_webhook_events.create_index("orderId", name="orderId")

    atlas_db.idempotency_records.create_index(
        [("userId", pymongo.ASCENDING), ("idempotencyKey", pymongo.ASCENDING)],
        unique=True,
        name="idx_unique_user_idempotency_key",
    )
    atlas_db.menu_items.create_index("restaurantId", name="restaurantId")

    return created


def verify_transactions(atlas_client) -> bool:
    hello = atlas_client.admin.command("hello")
    is_replica_set = bool(hello.get("setName"))
    print(f"Replica set detected: {is_replica_set} (setName={hello.get('setName')})")
    if not is_replica_set:
        return False
    # Quick real transaction ping test on a temporary collection then abort (no garbage left behind).
    with atlas_client.start_session() as session:
        with session.start_transaction():
            atlas_client[DB_NAME]["counters"].find_one({}, session=session)
            session.abort_transaction()
    print("Transaction verification: PASSED (start_transaction + abort_transaction succeeded)")
    return True


def migrate():
    atlas_uri = load_atlas_uri()

    atlas_client = pymongo.MongoClient(atlas_uri, serverSelectionTimeoutMS=15000)
    atlas_client.admin.command("ping")
    print(f"Connected to MongoDB Atlas successfully. Target database: {DB_NAME}")

    atlas_db = atlas_client[DB_NAME]
    created_cols = ensure_collections_and_indexes(atlas_db)
    print(f"Collections explicitly created: {created_cols}")
    print(f"All Atlas collections: {sorted(atlas_db.list_collection_names())}")

    tx_ok = verify_transactions(atlas_client)
    print(f"Atlas supports transactions: {tx_ok}")

    local_client = pymongo.MongoClient(LOCAL_URI, serverSelectionTimeoutMS=5000)
    local_client.admin.command("ping")
    local_db = local_client[DB_NAME]
    now = datetime.now(timezone.utc)

    print("\n=== MIGRATION REPORT ===")
    for name in COLLECTIONS:
        local_col = local_db[name]
        atlas_col = atlas_db[name]
        local_count = local_col.count_documents({})
        atlas_before = atlas_col.count_documents({})
        migrated = 0
        skipped = 0
        conflicts = 0

        for doc in local_col.find({}):
            if name == "rider_locations":
                updated_at = doc.get("updatedAt")
                if updated_at is not None:
                    if updated_at.tzinfo is None:
                        updated_at = updated_at.replace(tzinfo=timezone.utc)
                    age_sec = (now - updated_at).total_seconds()
                    if age_sec > RIDER_OFFLINE_SECONDS:
                        doc["online"] = False

            try:
                atlas_col.insert_one(doc)
                migrated += 1
            except DuplicateKeyError:
                skipped += 1
                conflicts += 1

        atlas_after = atlas_col.count_documents({})
        print(
            f"{name:24s} | local={local_count:3d} | atlas_before={atlas_before:3d} "
            f"| migrated={migrated:3d} | skipped/dup={skipped:3d} | atlas_after={atlas_after:3d}"
        )

    atlas_client.close()
    local_client.close()
    print("\nMigration completed safely. Local database was NOT modified or deleted.")


if __name__ == "__main__":
    migrate()
