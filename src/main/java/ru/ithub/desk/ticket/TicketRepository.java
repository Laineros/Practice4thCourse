package ru.ithub.desk.ticket;

import static ru.ithub.desk.ticket.TicketData.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import ru.ithub.desk.report.ReportSource;

@Repository
public class TicketRepository implements ReportSource {
    private final JdbcClient db;

    public TicketRepository(JdbcClient db) {
        this.db = db;
    }

    public List<Category> categories() {
        return db.sql("SELECT id, name FROM categories ORDER BY id").query(Category.class).list();
    }

    public boolean categoryExists(long id) {
        return db.sql("SELECT EXISTS(SELECT FROM categories WHERE id = ?)")
                .param(id)
                .query(Boolean.class)
                .single();
    }

    public Ticket insert(Create request, Instant now) {
        return db.sql(
                        """
                INSERT INTO tickets(title, description, category_id, priority, created_at, due_at)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING *
                """)
                .params(
                        request.title(),
                        request.description(),
                        request.categoryId(),
                        request.priority().name(),
                        Timestamp.from(now),
                        timestamp(request.dueAt()))
                .query(ticketAt(now))
                .single();
    }

    public Optional<Ticket> find(long id, Instant now, boolean forUpdate) {
        return db.sql("SELECT * FROM tickets WHERE id = ?" + (forUpdate ? " FOR UPDATE" : ""))
                .param(id)
                .query(ticketAt(now))
                .optional();
    }

    public Ticket edit(long id, Edit request, Instant now) {
        return db.sql(
                        """
                UPDATE tickets SET description = ?, priority = ?, due_at = ?
                WHERE id = ? RETURNING *
                """)
                .params(
                        request.description(),
                        request.priority().name(),
                        timestamp(request.dueAt()),
                        id)
                .query(ticketAt(now))
                .single();
    }

    public Ticket setStatus(long id, Status target, Instant now) {
        return db.sql("UPDATE tickets SET status = ?, closed_at = ? WHERE id = ? RETURNING *")
                .params(target.name(), target.isOpen() ? null : Timestamp.from(now), id)
                .query(ticketAt(now))
                .single();
    }

    public void appendHistory(long id, Status from, Status to, Instant now) {
        db.sql(
                        """
                INSERT INTO status_history(ticket_id, from_status, to_status, changed_at)
                VALUES (?, ?, ?, ?)
                """)
                .params(id, from.name(), to.name(), Timestamp.from(now))
                .update();
    }

    public List<HistoryEntry> history(long id) {
        return db.sql(
                        """
                SELECT from_status, to_status, changed_at FROM status_history
                WHERE ticket_id = ? ORDER BY id
                """)
                .param(id)
                .query(
                        (rs, i) ->
                                new HistoryEntry(
                                        Status.valueOf(rs.getString("from_status")),
                                        Status.valueOf(rs.getString("to_status")),
                                        instant(rs, "changed_at")))
                .list();
    }

    public Page search(Filter filter, Instant now) {
        List<String> conditions = new ArrayList<>();
        Map<String, Object> args = new HashMap<>();
        if (filter.categoryId() != null) {
            conditions.add("category_id = :category");
            args.put("category", filter.categoryId());
        }
        if (filter.priority() != null) {
            conditions.add("priority = :priority");
            args.put("priority", filter.priority().name());
        }
        if (filter.status() != null) {
            conditions.add("status = :status");
            args.put("status", filter.status().name());
        }
        if (filter.overdue() != null) {
            conditions.add(
                    "(status IN ('NEW','IN_PROGRESS') AND due_at IS NOT NULL AND due_at < :now) = :overdue");
            args.put("now", Timestamp.from(now));
            args.put("overdue", filter.overdue());
        }
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        long total =
                db.sql("SELECT count(*) FROM tickets" + where)
                        .params(args)
                        .query(Long.class)
                        .single();
        List<Ticket> items =
                db.sql(
                                "SELECT * FROM tickets"
                                        + where
                                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset")
                        .params(args)
                        .param("limit", filter.size())
                        .param("offset", (long) filter.page() * filter.size())
                        .query(ticketAt(now))
                        .list();
        return new Page(items, filter.page(), filter.size(), total);
    }

    @Override
    public List<Row> createdBetween(Instant from, Instant to) {
        return db.sql(
                        """
                SELECT status, priority, created_at, due_at, closed_at FROM tickets
                WHERE created_at >= ? AND created_at < ?
                """)
                .params(Timestamp.from(from), Timestamp.from(to))
                .query(
                        (rs, i) ->
                                new Row(
                                        Status.valueOf(rs.getString("status")),
                                        Priority.valueOf(rs.getString("priority")),
                                        instant(rs, "created_at"),
                                        instant(rs, "due_at"),
                                        instant(rs, "closed_at")))
                .list();
    }

    private static RowMapper<Ticket> ticketAt(Instant now) {
        return (rs, i) -> {
            Status status = Status.valueOf(rs.getString("status"));
            Instant due = instant(rs, "due_at");
            return new Ticket(
                    rs.getLong("id"),
                    rs.getString("title"),
                    rs.getString("description"),
                    rs.getLong("category_id"),
                    Priority.valueOf(rs.getString("priority")),
                    status,
                    instant(rs, "created_at"),
                    due,
                    instant(rs, "closed_at"),
                    Ticket.isOverdue(status, due, now));
        };
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
