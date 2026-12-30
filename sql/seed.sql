-- Dados FICTICIOS de demonstracao (equipamentos e pessoas inventados).
-- Datas relativas a CURRENT_DATE para existir um emprestimo atrasado em qualquer dia.
INSERT INTO assets (id, code, name, category, serial_number, location, status) VALUES
  (1, 'NB-001', 'Notebook de estudo (ficticio)',   'Informatica', 'SN-FICTICIO-001', 'Sala de estudo', 'LOANED'),
  (2, 'TL-001', 'Multimetro (ficticio)',           'Instrumento', 'SN-FICTICIO-002', 'Bancada',        'AVAILABLE'),
  (3, 'PR-001', 'Projetor (ficticio)',             'Audiovisual', 'SN-FICTICIO-003', 'Armario A',      'MAINTENANCE'),
  (4, 'NB-002', 'Notebook reserva (ficticio)',     'Informatica', 'SN-FICTICIO-004', 'Sala de estudo', 'AVAILABLE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO loans (id, asset_id, borrower_name, borrower_email, loaned_at, due_date, returned_at, status, notes, return_notes) VALUES
  -- ativo e atrasado (prazo venceu ha 3 dias)
  (1, 1, 'Pessoa Exemplo', 'pessoa.exemplo@empresa-ficticia.com',
      CURRENT_DATE - INTERVAL '10 days', CURRENT_DATE - INTERVAL '3 days', NULL, 'ACTIVE', 'Emprestimo ficticio', NULL),
  -- devolvido com atraso (historico)
  (2, 2, 'Outra Pessoa Exemplo', 'outra.exemplo@empresa-ficticia.com',
      CURRENT_DATE - INTERVAL '30 days', CURRENT_DATE - INTERVAL '23 days', CURRENT_DATE - INTERVAL '20 days',
      'RETURNED_LATE', NULL, 'Devolvido ficticio com atraso')
ON CONFLICT (id) DO NOTHING;

SELECT setval('assets_id_seq', (SELECT MAX(id) FROM assets));
SELECT setval('loans_id_seq',  (SELECT MAX(id) FROM loans));
