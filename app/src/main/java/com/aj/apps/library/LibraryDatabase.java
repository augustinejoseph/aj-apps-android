package com.aj.apps.library;

import androidx.annotation.NonNull;
import androidx.room.*;
import java.util.List;

@Database(entities = {LibraryDatabase.Record.class, LibraryDatabase.Operation.class}, version = 1)
public abstract class LibraryDatabase extends RoomDatabase {
    public abstract LibraryDao library();
    @Entity(tableName = "records", primaryKeys = {"owner", "id"})
    public static class Record {
        @NonNull public String owner = "";
        @NonNull public String id = "";
        @NonNull public String json = "{}";
    }
    @Entity(tableName = "operations", primaryKeys = {"owner", "id"})
    public static class Operation {
        @NonNull public String owner = "";
        @NonNull public String id = "";
        @NonNull public String book = "";
        @NonNull public String kind = "";
        @NonNull public String json = "{}";
        @NonNull public String error = "";
        public long created;
    }
    @Dao public interface LibraryDao {
        @Query("SELECT * FROM records WHERE owner = :owner") List<Record> records(String owner);
        @Query("SELECT * FROM records WHERE owner = :owner AND id = :id") Record record(String owner, String id);
        @Insert(onConflict = OnConflictStrategy.REPLACE) void put(Record record);
        @Query("DELETE FROM records WHERE owner = :owner AND id = :id") void remove(String owner, String id);
        @Query("DELETE FROM records WHERE owner = :owner") void discardRecords(String owner);
        @Insert(onConflict = OnConflictStrategy.REPLACE) void queue(Operation operation);
        @Query("SELECT * FROM operations WHERE owner = :owner ORDER BY created, rowid") List<Operation> operations(String owner);
        @Query("DELETE FROM operations WHERE owner = :owner AND id = :id") void acknowledge(String owner, String id);
        @Query("DELETE FROM operations WHERE owner = :owner AND book = :book") void discardBookOperations(String owner, String book);
        @Query("DELETE FROM operations WHERE owner = :owner") void discardOperations(String owner);
        @Query("UPDATE operations SET error = :error WHERE owner = :owner AND id = :id") void error(String owner, String id, String error);
    }
}
