USE pizzeria;

-- Demo data is intended for an empty database created by create_script.sql.

INSERT INTO app_user (id, email, password_hash, first_name, last_name, phone, street, city, postal_code, role) VALUES
  (1, 'jana.novakova@example.sk', '$2a$10$tCoD1GFpg1AWtQUdLkIYH.9LXSE5m.m9xUzJQtVqXkqGDduc2WEXK', 'Jana', 'Nováková', '0911111111', 'Hlavná 12', 'Nitra', '94901', 'CUSTOMER'),
  (2, 'peter.kovac@example.sk', '$2a$10$tCoD1GFpg1AWtQUdLkIYH.9LXSE5m.m9xUzJQtVqXkqGDduc2WEXK', 'Peter', 'Kováč', '0922222222', 'Školská 8', 'Nitra', '94901', 'CUSTOMER'),
  (3, 'martin.horvath@example.sk', '$2a$10$tCoD1GFpg1AWtQUdLkIYH.9LXSE5m.m9xUzJQtVqXkqGDduc2WEXK', 'Martin', 'Horváth', '0933333333', NULL, NULL, NULL, 'COOK'),
  (4, 'lucia.mala@example.sk', '$2a$10$tCoD1GFpg1AWtQUdLkIYH.9LXSE5m.m9xUzJQtVqXkqGDduc2WEXK', 'Lucia', 'Malá', '0944444444', NULL, NULL, NULL, 'COOK'),
  (5, 'tomas.biely@example.sk', '$2a$10$tCoD1GFpg1AWtQUdLkIYH.9LXSE5m.m9xUzJQtVqXkqGDduc2WEXK', 'Tomáš', 'Biely', '0955555555', NULL, NULL, NULL, 'COURIER'),
  (6, 'zuzana.hruba@example.sk', '$2a$10$tCoD1GFpg1AWtQUdLkIYH.9LXSE5m.m9xUzJQtVqXkqGDduc2WEXK', 'Zuzana', 'Hrubá', '0966666666', NULL, NULL, NULL, 'COURIER');

INSERT INTO pizza (id, name, slug, description) VALUES
  (1, 'Margherita', 'margherita', 'Klasická pizza s mozzarellou a bazalkou.'),
  (2, 'Šunková', 'sunkova', 'Pizza so šunkou a mozzarellou.'),
  (3, 'Šampiňónová', 'sampinonova', 'Pizza so šampiňónmi a mozzarellou.'),
  (4, 'Gazdovská', 'gazdovska', 'Pizza so slaninou, cibuľou a syrom.'),
  (5, 'Kuracia', 'kuracia', 'Pizza s kuracím mäsom, kukuricou a syrom.'),
  (6, 'Salámová', 'salamova', 'Pizza so salámou, paprikou a mozzarellou.'),
  (7, 'Zeleninová', 'zeleninova', 'Pizza s paprikou, kukuricou a olivami.'),
  (8, 'Syrová', 'syrova', 'Smotanová pizza s mozzarellou a eidamom.'),
  (9, 'Havajská', 'havajska', 'Pizza so šunkou, ananásom a mozzarellou.'),
  (10, 'Slaninová', 'slaninova', 'Smotanová pizza so slaninou, cibuľou a syrom.');

INSERT INTO pizza_variant (id, pizza_id, size, size_label, diameter_cm, price) VALUES
  (1, 1, 'SMALL', 'Malá', 25, 7.00), (2, 1, 'MEDIUM', 'Stredná', 32, 8.50), (3, 1, 'LARGE', 'Veľká', 40, 10.00),
  (4, 2, 'SMALL', 'Malá', 25, 8.00), (5, 2, 'MEDIUM', 'Stredná', 32, 9.50), (6, 2, 'LARGE', 'Veľká', 40, 11.00),
  (7, 3, 'SMALL', 'Malá', 25, 8.50), (8, 3, 'MEDIUM', 'Stredná', 32, 10.00), (9, 3, 'LARGE', 'Veľká', 40, 11.50),
  (10, 4, 'SMALL', 'Malá', 25, 9.00), (11, 4, 'MEDIUM', 'Stredná', 32, 10.50), (12, 4, 'LARGE', 'Veľká', 40, 12.00),
  (13, 5, 'SMALL', 'Malá', 25, 9.50), (14, 5, 'MEDIUM', 'Stredná', 32, 11.00), (15, 5, 'LARGE', 'Veľká', 40, 12.50),
  (16, 6, 'SMALL', 'Malá', 25, 9.00), (17, 6, 'MEDIUM', 'Stredná', 32, 10.50), (18, 6, 'LARGE', 'Veľká', 40, 12.00),
  (19, 7, 'SMALL', 'Malá', 25, 8.00), (20, 7, 'MEDIUM', 'Stredná', 32, 9.50), (21, 7, 'LARGE', 'Veľká', 40, 11.00),
  (22, 8, 'SMALL', 'Malá', 25, 9.00), (23, 8, 'MEDIUM', 'Stredná', 32, 10.50), (24, 8, 'LARGE', 'Veľká', 40, 12.00),
  (25, 9, 'SMALL', 'Malá', 25, 9.50), (26, 9, 'MEDIUM', 'Stredná', 32, 11.00), (27, 9, 'LARGE', 'Veľká', 40, 12.50),
  (28, 10, 'SMALL', 'Malá', 25, 9.00), (29, 10, 'MEDIUM', 'Stredná', 32, 10.50), (30, 10, 'LARGE', 'Veľká', 40, 12.00);

INSERT INTO ingredient (id, name, type) VALUES
  (1, 'Paradajkový základ', 'BASE_TOMATO'),
  (2, 'Smotanový základ', 'BASE_CREAM'),
  (3, 'Mozzarella', 'VEGETARIAN'),
  (4, 'Eidam', 'VEGETARIAN'),
  (5, 'Šunka', 'MEAT'),
  (6, 'Slanina', 'MEAT'),
  (7, 'Kuracie mäso', 'MEAT'),
  (8, 'Saláma', 'MEAT'),
  (9, 'Šampiňóny', 'VEGAN'),
  (10, 'Kukurica', 'VEGAN'),
  (11, 'Cibuľa', 'VEGAN'),
  (12, 'Olivy', 'VEGAN'),
  (13, 'Paprika', 'VEGAN'),
  (14, 'Bazalka', 'VEGAN'),
  (15, 'Ananás', 'VEGAN');

INSERT INTO tag (id, name) VALUES
  (1, 'Vegetariánska'),
  (2, 'Mäsová'),
  (3, 'Klasická'),
  (4, 'Smotanová'),
  (5, 'Zeleninová');

INSERT INTO pizza_ingredient (pizza_id, ingredient_id) VALUES
  (1, 1), (1, 3), (1, 14),
  (2, 1), (2, 3), (2, 5),
  (3, 1), (3, 3), (3, 9),
  (4, 1), (4, 4), (4, 6), (4, 11),
  (5, 1), (5, 3), (5, 7), (5, 10),
  (6, 1), (6, 3), (6, 8), (6, 13),
  (7, 1), (7, 10), (7, 12), (7, 13),
  (8, 2), (8, 3), (8, 4),
  (9, 1), (9, 3), (9, 5), (9, 15),
  (10, 2), (10, 4), (10, 6), (10, 11);

INSERT INTO pizza_tag (pizza_id, tag_id) VALUES
  (1, 1), (1, 3),
  (2, 2), (2, 3),
  (3, 1),
  (4, 2),
  (5, 2),
  (6, 2),
  (7, 1), (7, 5),
  (8, 1), (8, 4),
  (9, 2),
  (10, 2), (10, 4);

INSERT INTO cart (id, user_id) VALUES
  (1, 1);

INSERT INTO cart_item (id, cart_id, pizza_variant_id, quantity) VALUES
  (1, 1, 8, 1),
  (2, 1, 23, 2);

INSERT INTO discount_code (id, code, percent, user_id, used) VALUES
  (1, 'VITAJ10', 10, 1, FALSE);

INSERT INTO customer_order
  (id, user_id, status, customer_name, customer_email, customer_phone, delivery_street, delivery_city, delivery_postal_code, note, subtotal, discount_amount, total_price, cook_id, courier_id, created_at, updated_at)
VALUES
  (1, 1, 'NEW', 'Jana Nováková', 'jana.novakova@example.sk', '0911111111', 'Hlavná 12', 'Nitra', '94901', 'Prosím zazvoniť.', 27.50, 0.00, 27.50, NULL, NULL, '2026-01-15 12:00:00', '2026-01-15 12:00:00'),
  (2, 2, 'PREPARING', 'Peter Kováč', 'peter.kovac@example.sk', '0922222222', 'Školská 8', 'Nitra', '94901', NULL, 20.50, 0.00, 20.50, 3, NULL, '2026-01-15 11:40:00', '2026-01-15 11:45:00'),
  (3, 1, 'READY', 'Jana Nováková', 'jana.novakova@example.sk', '0911111111', 'Hlavná 12', 'Nitra', '94901', NULL, 22.00, 0.00, 22.00, 4, NULL, '2026-01-15 11:20:00', '2026-01-15 11:40:00'),
  (4, 2, 'OUT_FOR_DELIVERY', 'Peter Kováč', 'peter.kovac@example.sk', '0922222222', 'Školská 8', 'Nitra', '94901', 'Druhý vchod.', 21.50, 0.00, 21.50, 3, 5, '2026-01-15 11:00:00', '2026-01-15 11:30:00'),
  (5, 1, 'DELIVERED', 'Jana Nováková', 'jana.novakova@example.sk', '0911111111', 'Hlavná 12', 'Nitra', '94901', NULL, 34.00, 0.00, 34.00, 4, 6, '2026-01-15 10:00:00', '2026-01-15 10:50:00'),
  (6, 2, 'CANCELLED', 'Peter Kováč', 'peter.kovac@example.sk', '0922222222', 'Školská 8', 'Nitra', '94901', 'Objednávka zrušená zákazníkom.', 16.00, 0.00, 16.00, NULL, NULL, '2026-01-15 09:00:00', '2026-01-15 09:05:00');

INSERT INTO order_item (id, order_id, pizza_variant_id, pizza_name, size_label, unit_price, quantity, line_total) VALUES
  (1, 1, 2, 'Margherita', 'Stredná', 8.50, 1, 8.50),
  (2, 1, 5, 'Šunková', 'Stredná', 9.50, 2, 19.00),
  (3, 2, 9, 'Šampiňónová', 'Veľká', 11.50, 1, 11.50),
  (4, 2, 10, 'Gazdovská', 'Malá', 9.00, 1, 9.00),
  (5, 3, 14, 'Kuracia', 'Stredná', 11.00, 2, 22.00),
  (6, 4, 18, 'Salámová', 'Veľká', 12.00, 1, 12.00),
  (7, 4, 20, 'Zeleninová', 'Stredná', 9.50, 1, 9.50),
  (8, 5, 24, 'Syrová', 'Veľká', 12.00, 1, 12.00),
  (9, 5, 26, 'Havajská', 'Stredná', 11.00, 2, 22.00),
  (10, 6, 28, 'Slaninová', 'Malá', 9.00, 1, 9.00),
  (11, 6, 1, 'Margherita', 'Malá', 7.00, 1, 7.00);

INSERT INTO order_status_history (id, order_id, old_status, new_status, changed_by, changed_at) VALUES
  (1, 1, NULL, 'NEW', 1, '2026-01-15 12:00:00'),
  (2, 2, NULL, 'NEW', 2, '2026-01-15 11:40:00'),
  (3, 2, 'NEW', 'PREPARING', 3, '2026-01-15 11:45:00'),
  (4, 3, NULL, 'NEW', 1, '2026-01-15 11:20:00'),
  (5, 3, 'NEW', 'PREPARING', 4, '2026-01-15 11:25:00'),
  (6, 3, 'PREPARING', 'READY', 4, '2026-01-15 11:40:00'),
  (7, 4, NULL, 'NEW', 2, '2026-01-15 11:00:00'),
  (8, 4, 'NEW', 'PREPARING', 3, '2026-01-15 11:05:00'),
  (9, 4, 'PREPARING', 'READY', 3, '2026-01-15 11:25:00'),
  (10, 4, 'READY', 'OUT_FOR_DELIVERY', 5, '2026-01-15 11:30:00'),
  (11, 5, NULL, 'NEW', 1, '2026-01-15 10:00:00'),
  (12, 5, 'NEW', 'PREPARING', 4, '2026-01-15 10:05:00'),
  (13, 5, 'PREPARING', 'READY', 4, '2026-01-15 10:25:00'),
  (14, 5, 'READY', 'OUT_FOR_DELIVERY', 6, '2026-01-15 10:30:00'),
  (15, 5, 'OUT_FOR_DELIVERY', 'DELIVERED', 6, '2026-01-15 10:50:00'),
  (16, 6, NULL, 'NEW', 2, '2026-01-15 09:00:00'),
  (17, 6, 'NEW', 'CANCELLED', 2, '2026-01-15 09:05:00');
