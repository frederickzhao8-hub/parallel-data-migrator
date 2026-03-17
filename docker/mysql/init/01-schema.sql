CREATE TABLE IF NOT EXISTS customers (
    id BIGINT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS orders (
    id BIGINT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    total DECIMAL(10, 2) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

INSERT INTO customers (id, name, email, created_at) VALUES
    (1, 'Alice Johnson', 'alice@example.com', '2026-03-15 09:30:00'),
    (2, 'Ben Smith', 'ben@example.com', '2026-03-15 10:15:00'),
    (3, 'Carla Davis', 'carla@example.com', '2026-03-15 11:45:00');

INSERT INTO orders (id, customer_id, status, total, created_at) VALUES
    (1001, 1, 'NEW', 129.99, '2026-03-16 08:00:00'),
    (1002, 1, 'PAID', 59.50, '2026-03-16 08:05:00'),
    (1003, 2, 'SHIPPED', 200.00, '2026-03-16 08:10:00'),
    (1004, 2, 'NEW', 15.75, '2026-03-16 08:15:00'),
    (1005, 3, 'CANCELLED', 42.00, '2026-03-16 08:20:00'),
    (1006, 3, 'PAID', 88.25, '2026-03-16 08:25:00');
