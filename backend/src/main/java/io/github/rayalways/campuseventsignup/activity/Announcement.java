package io.github.rayalways.campuseventsignup.activity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

record Announcement(String body, String announcementVersion, String publishedAt) {
    static Announcement read(ResultSet row) throws SQLException {
        String body = row.getString("announcement_body");
        if (body == null) return null;
        return at(body, row.getString("announcement_version"),
            row.getObject("announcement_published_at", LocalDateTime.class));
    }

    static Announcement at(String body, String version, LocalDateTime publishedAt) {
        return new Announcement(body, version, publishedAt.toInstant(ZoneOffset.UTC).toString());
    }
}
