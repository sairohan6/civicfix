-- Starting data for a campus or gated community. A super admin will be able to change it later.
INSERT INTO department (name) VALUES
  ('Roads and Grounds'),
  ('Electrical'),
  ('Sanitation'),
  ('Water and Drainage');

INSERT INTO category (name, department_id, duplicate_radius_m, sla_hours, safety_weight)
SELECT c.name, d.id, c.radius, c.sla, c.safety
FROM (VALUES
  ('Pothole or damaged road',  'Roads and Grounds',  20,  72, 0.80),
  ('Fallen tree or branch',    'Roads and Grounds',  20,  24, 0.90),
  ('Broken street light',      'Electrical',         20,  48, 0.60),
  ('Exposed or damaged wiring','Electrical',         20,  12, 1.00),
  ('Uncollected garbage',      'Sanitation',         50,  48, 0.40),
  ('Water leak',               'Water and Drainage', 30,  24, 0.50),
  ('Blocked drain or sewage',  'Water and Drainage', 30,  24, 0.70)
) AS c (name, department, radius, sla, safety)
JOIN department d ON d.name = c.department;
