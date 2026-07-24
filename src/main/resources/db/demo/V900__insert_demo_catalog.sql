insert into warehouses (id, code, name, active, created_at)
values (
    '10000000-0000-0000-0000-000000000001',
    'MSK-01',
    'Moscow Fulfillment Center',
    true,
    current_timestamp
)
on conflict (code) do nothing;

insert into products (id, sku, name, active, created_at)
values
    (
        '20000000-0000-0000-0000-000000000001',
        'RF-LAPTOP-001',
        'RetailFlow Demo Laptop',
        true,
        current_timestamp
    ),
    (
        '20000000-0000-0000-0000-000000000002',
        'RF-SCANNER-001',
        'RetailFlow Demo Barcode Scanner',
        true,
        current_timestamp
    )
on conflict (sku) do nothing;

insert into stock_items (
    id,
    warehouse_id,
    product_id,
    on_hand,
    reserved,
    version,
    updated_at
)
values
    (
        '30000000-0000-0000-0000-000000000001',
        '10000000-0000-0000-0000-000000000001',
        '20000000-0000-0000-0000-000000000001',
        25,
        0,
        0,
        current_timestamp
    ),
    (
        '30000000-0000-0000-0000-000000000002',
        '10000000-0000-0000-0000-000000000001',
        '20000000-0000-0000-0000-000000000002',
        100,
        0,
        0,
        current_timestamp
    )
on conflict (warehouse_id, product_id) do nothing;

