package com.aj.apps.journal;

import androidx.annotation.NonNull;
import androidx.room.*;
import java.util.List;

@Database(entities = {ProofDatabase.Session.class, ProofDatabase.Segment.class}, version = 1)
public abstract class ProofDatabase extends RoomDatabase {
    public abstract ManifestDao manifest();

    @Entity(tableName = "sessions")
    public static class Session {
        @PrimaryKey @NonNull public String id = "";
        @NonNull public String owner = "device-proof";
        public long startedAt;
        @NonNull public String state = "recording";
        @NonNull public String message = "";
    }

    @Entity(tableName = "segments", primaryKeys = {"sessionId", "sequence"},
        foreignKeys = @ForeignKey(entity = Session.class, parentColumns = "id", childColumns = "sessionId"))
    public static class Segment {
        @NonNull public String sessionId = "";
        public int sequence;
        public long bytes;
        @NonNull public String sha256 = "";
    }

    @Dao
    public interface ManifestDao {
        @Query("DELETE FROM segments WHERE sessionId IN (SELECT id FROM sessions WHERE owner = :owner)") void discardSegments(String owner);
        @Query("DELETE FROM sessions WHERE owner = :owner") void discardSessions(String owner);
        @Query("SELECT * FROM sessions ORDER BY startedAt DESC") List<Session> sessions();
        @Query("SELECT * FROM segments WHERE sessionId = :id ORDER BY sequence") List<Segment> segments(String id);
        @Insert void insertSession(Session session);
        @Insert(onConflict = OnConflictStrategy.IGNORE) void insertSegment(Segment segment);
        @Query("UPDATE sessions SET state = :state, message = :message WHERE id = :id")
        void finish(String id, String state, String message);
    }
}
