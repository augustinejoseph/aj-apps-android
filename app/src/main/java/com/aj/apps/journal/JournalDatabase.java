package com.aj.apps.journal;

import androidx.annotation.NonNull;
import androidx.room.*;
import java.util.List;

@Database(entities = {JournalDatabase.Record.class, JournalDatabase.Mutation.class}, version = 1)
public abstract class JournalDatabase extends RoomDatabase {
    public abstract JournalDao journal();
    @Entity(tableName = "records", primaryKeys = {"owner", "id"})
    public static class Record {
        @NonNull public String owner = "";
        @NonNull public String id = "";
        @NonNull public String json = "{}";
        @NonNull public String status = "Saved locally";
    }
    @Entity(tableName = "mutations", primaryKeys = {"owner", "entryId"})
    public static class Mutation {
        @NonNull public String owner = "";
        @NonNull public String entryId = "";
        @NonNull public String operationId = "";
        @NonNull public String json = "{}";
        @NonNull public String kind = "save";
        public long createdAt;
    }
    @Dao public interface JournalDao {
        @Query("DELETE FROM mutations WHERE owner = :owner") void discardMutations(String owner);
        @Query("DELETE FROM records WHERE owner = :owner") void discardRecords(String owner);
        @Query("SELECT * FROM records WHERE owner = :owner") List<Record> records(String owner);
        @Query("SELECT * FROM records WHERE owner = :owner AND id = :id") Record record(String owner, String id);
        @Insert(onConflict = OnConflictStrategy.REPLACE) void putRecord(Record record);
        @Insert(onConflict = OnConflictStrategy.REPLACE) void putMutation(Mutation mutation);
        @Query("SELECT * FROM mutations WHERE owner = :owner ORDER BY createdAt") List<Mutation> mutations(String owner);
        @Query("SELECT * FROM mutations WHERE owner = :owner AND entryId = :id") Mutation mutation(String owner, String id);
        @Query("DELETE FROM mutations WHERE owner = :owner AND entryId = :id AND operationId = :operation") void acknowledge(String owner, String id, String operation);
        @Query("UPDATE records SET status = :status WHERE owner = :owner AND id = :id") void status(String owner, String id, String status);
    }
}
