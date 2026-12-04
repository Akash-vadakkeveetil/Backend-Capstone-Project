-- Seed catalogue data taken from the wireframes (no users / credentials seeded)

INSERT INTO categories (name) VALUES
 ('Fiction'), ('Non-fiction'), ('Romance'), ('Mystery'), ('Science Fiction'), ('Fantasy'),
 ('Historical'), ('Biography'), ('Self-help'), ('Memoir'), ('Travel'), ('Cooking'),
 ('Children''s'), ('Young Adult'), ('Comics & Graphic Novels'), ('Poetry'), ('Drama'),
 ('Science'), ('Philosophy'), ('Religion'), ('Language Learning'), ('Thriller'), ('Horror');

INSERT INTO publishers (name) VALUES
 ('ABC Publishers'), ('Lumen Books'), ('Northstar Press'), ('Harbor House');

INSERT INTO authors (name, bio) VALUES
 ('Arjun Patel',   'Author focused on productivity and focus.'),
 ('Raj Patel',     'Author writing on learning and mindset.'),
 ('James Wright',  'Author of practical guides to achieving goals.'),
 ('James Adams',   'Author of suspense and horror fiction.'),
 ('Jessica Martin','Author of romance and drama.'),
 ('Laura Mitchell','Author of science fiction and thrillers.'),
 ('Daniel Reed',   'Writer, minimalist and productivity coach based in San Francisco.'),
 ('Clara Nelson',  'Author of mystery and horror fiction.'),
 ('Emily Parker',  'Author of children''s fiction.');

INSERT INTO books (title, description, author_id, publisher_id, language, format, price, stock, units_sold)
SELECT v.title, v.descr, a.id, p.id, 'English', v.fmt, v.price, v.stock, v.sold
FROM (VALUES
 ('The Art of Focus',        'Practical guide to mastering focus and boosting productivity every day.', 'Arjun Patel',   'ABC Publishers',  'PAPERBACK', 399.00, 50, 120),
 ('The Art of Learning',     'Master the mindset and methods for effective lifelong learning.',         'Raj Patel',     'ABC Publishers',  'PAPERBACK', 259.00, 50,  90),
 ('The Path to Success',     'A practical guide to achieving goals with clarity and confidence.',       'James Wright',  'Lumen Books',     'PAPERBACK', 359.00, 50, 140),
 ('The Midnight Hour',       'Haunting tale of a man''s journey and the shadows of a forgotten past.',  'James Adams',   'Northstar Press', 'PAPERBACK', 299.00, 40, 200),
 ('Beneath the Stars',       'A heartwarming tale where two souls discover who you need.',              'Jessica Martin','Harbor House',    'HARDCOVER', 499.00, 30, 180),
 ('The Final Frontier',      'A mission to space secrets to change humanity forever.',                  'Laura Mitchell','Northstar Press', 'PAPERBACK', 359.00, 40, 160),
 ('Joy of Minimalism',       'Declutter your life to uncover peace, clarity, and joy.',                 'Daniel Reed',   'ABC Publishers',  'PAPERBACK', 149.00, 60, 145),
 ('The Vanishing House',     'A chilling mystery unfolds within a house that disappears.',              'Clara Nelson',  'Harbor House',    'EBOOK',      99.00, 999, 75),
 ('The Lost Kitten',         'A heartwarming tale of courage, friendship, and feline adventure.',       'Emily Parker',  'Lumen Books',     'HARDCOVER', 339.00, 35,  60)
) AS v(title, descr, author, publisher, fmt, price, stock, sold)
JOIN authors a ON a.name = v.author
JOIN publishers p ON p.name = v.publisher;

INSERT INTO book_categories (book_id, category_id)
SELECT b.id, c.id
FROM (VALUES
 ('The Art of Focus','Non-fiction'), ('The Art of Focus','Self-help'),
 ('The Art of Learning','Non-fiction'), ('The Art of Learning','Self-help'),
 ('The Path to Success','Non-fiction'), ('The Path to Success','Self-help'),
 ('Joy of Minimalism','Non-fiction'), ('Joy of Minimalism','Self-help'),
 ('The Midnight Hour','Fiction'), ('The Midnight Hour','Thriller'), ('The Midnight Hour','Horror'),
 ('Beneath the Stars','Fiction'), ('Beneath the Stars','Romance'), ('Beneath the Stars','Drama'),
 ('The Final Frontier','Fiction'), ('The Final Frontier','Thriller'), ('The Final Frontier','Science Fiction'),
 ('The Vanishing House','Fiction'), ('The Vanishing House','Horror'), ('The Vanishing House','Mystery'),
 ('The Lost Kitten','Fiction'), ('The Lost Kitten','Children''s')
) AS v(title, category)
JOIN books b ON b.title = v.title
JOIN categories c ON c.name = v.category;

INSERT INTO coupons (code, discount_type, discount_value, active) VALUES
 ('SAVE100', 'FLAT', 100.00, TRUE),
 ('WELCOME10', 'PERCENT', 10.00, TRUE);
