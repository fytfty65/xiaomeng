package com.omniroute.app.core.data;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.room.*;

@Database(entities = RouteDatabase.Draft.class, version = 1, exportSchema = false)
public abstract class RouteDatabase extends RoomDatabase {
    @Entity(primaryKeys = {"owner", "trip"})
    public static class Draft {
        @NonNull public String owner = "";
        @NonNull public String trip = "";
        @NonNull public String revision = "";
        @NonNull public String base = "";
        @NonNull public String content = "";
        public int day;
    }

    @Dao
    public interface Drafts {
        @Query("SELECT * FROM Draft WHERE owner=:owner AND trip=:trip")
        Draft get(String owner, String trip);
        @Query("SELECT * FROM Draft WHERE owner=:owner ORDER BY rowid DESC LIMIT 1")
        Draft latest(String owner);
        @Insert(onConflict = OnConflictStrategy.REPLACE)
        void put(Draft value);
        @Query("DELETE FROM Draft WHERE owner=:owner AND trip=:trip AND revision=:revision")
        int remove(String owner, String trip, String revision);
    }

    public abstract Drafts drafts();
    private static RouteDatabase instance;
    public static synchronized Drafts open(Context context) {
        if (instance == null) {
            instance = Room.databaseBuilder(context.getApplicationContext(), RouteDatabase.class, "route-drafts.db").build();
        }
        return instance.drafts();
    }
}
