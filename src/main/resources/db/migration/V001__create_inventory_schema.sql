create table warehouses (
    id uuid primary key,
    code varchar(32) not null,
    name varchar(160) not null,
    active boolean not null,
    created_at timestamptz not null,
    constraint uk_warehouses_code unique (code)
);

create table products (
    id uuid primary key,
    sku varchar(64) not null,
    name varchar(200) not null,
    active boolean not null,
    created_at timestamptz not null,
    constraint uk_products_sku unique (sku)
);

create table stock_items (
    id uuid primary key,
    warehouse_id uuid not null references warehouses (id),
    product_id uuid not null references products (id),
    on_hand bigint not null default 0,
    reserved bigint not null default 0,
    version bigint not null default 0,
    updated_at timestamptz not null,
    constraint uk_stock_warehouse_product unique (warehouse_id, product_id),
    constraint ck_stock_on_hand_non_negative check (on_hand >= 0),
    constraint ck_stock_reserved_non_negative check (reserved >= 0),
    constraint ck_stock_reserved_not_above_on_hand check (reserved <= on_hand)
);

create index ix_stock_items_warehouse on stock_items (warehouse_id);
create index ix_stock_items_product on stock_items (product_id);

create table reservations (
    id uuid primary key,
    order_reference varchar(100) not null,
    warehouse_id uuid not null references warehouses (id),
    status varchar(24) not null,
    expires_at timestamptz not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null default 0,
    constraint ck_reservation_status
        check (status in ('ACTIVE', 'COMMITTED', 'RELEASED', 'EXPIRED'))
);

create index ix_reservations_order_reference on reservations (order_reference);
create index ix_reservations_expiry on reservations (status, expires_at);

create table reservation_lines (
    id uuid primary key,
    reservation_id uuid not null references reservations (id) on delete cascade,
    stock_item_id uuid not null references stock_items (id),
    product_id uuid not null references products (id),
    quantity bigint not null,
    constraint uk_reservation_product unique (reservation_id, product_id),
    constraint ck_reservation_line_quantity check (quantity > 0)
);

create table stock_movements (
    id uuid primary key,
    stock_item_id uuid not null references stock_items (id),
    type varchar(32) not null,
    on_hand_delta bigint not null,
    reserved_delta bigint not null,
    reference_id varchar(100) not null,
    actor varchar(100) not null,
    correlation_id varchar(128) not null,
    created_at timestamptz not null,
    constraint ck_stock_movement_type check (
        type in (
            'RECEIPT',
            'WRITE_OFF',
            'TRANSFER_IN',
            'TRANSFER_OUT',
            'RESERVED',
            'RELEASED',
            'RESERVATION_COMMITTED'
        )
    )
);

create index ix_stock_movements_item_created
    on stock_movements (stock_item_id, created_at desc);
create index ix_stock_movements_reference on stock_movements (reference_id);
create index ix_stock_movements_correlation on stock_movements (correlation_id);

create table idempotency_records (
    id uuid primary key,
    operation_scope varchar(120) not null,
    idempotency_key varchar(128) not null,
    request_hash varchar(64) not null,
    response_body text not null,
    created_at timestamptz not null,
    constraint uk_idempotency_scope_key unique (operation_scope, idempotency_key)
);

create index ix_idempotency_created_at on idempotency_records (created_at);

create table outbox_events (
    id uuid primary key,
    aggregate_type varchar(80) not null,
    aggregate_id uuid not null,
    event_type varchar(100) not null,
    payload text not null,
    occurred_at timestamptz not null,
    published_at timestamptz,
    attempts integer not null default 0,
    last_error varchar(500)
);

create index ix_outbox_unpublished
    on outbox_events (occurred_at)
    where published_at is null;

