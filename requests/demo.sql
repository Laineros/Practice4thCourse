-- Демонстрационные данные добавляются один раз по явной команде.
BEGIN;
WITH sample(title, category_id, priority, status, due_hours, closed_hours) AS (
    VALUES ('[Демо] Восстановить доступ к VPN', 1, 'HIGH', 'NEW', -1, NULL::int),
           ('[Демо] Подключить сканер', 2, 'MEDIUM', 'IN_PROGRESS', 4, NULL),
           ('[Демо] Обновить редактор', 3, 'LOW', 'RESOLVED', -2, 2),
           ('[Демо] Заменить мышь', 2, 'LOW', 'CANCELLED', NULL, 1)
), inserted AS (
    INSERT INTO tickets(title, category_id, priority, status, created_at, due_at, closed_at)
    SELECT s.title, s.category_id, s.priority, s.status,
           now() - interval '24 hours', now() + s.due_hours * interval '1 hour',
           now() - interval '24 hours' + s.closed_hours * interval '1 hour'
    FROM sample s WHERE NOT EXISTS (SELECT 1 FROM tickets t WHERE t.title = s.title)
    RETURNING id, status, created_at, closed_at
)
INSERT INTO status_history(ticket_id, from_status, to_status, changed_at)
SELECT id, 'NEW', 'IN_PROGRESS', created_at + interval '30 minutes'
FROM inserted WHERE status IN ('IN_PROGRESS', 'RESOLVED')
UNION ALL
SELECT id, 'IN_PROGRESS', 'RESOLVED', closed_at FROM inserted WHERE status = 'RESOLVED'
UNION ALL
SELECT id, 'NEW', 'CANCELLED', closed_at FROM inserted WHERE status = 'CANCELLED'
ORDER BY 1, 4;
COMMIT;
