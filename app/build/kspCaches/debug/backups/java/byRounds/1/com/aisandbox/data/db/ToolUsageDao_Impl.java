package com.aisandbox.data.db;

import androidx.annotation.NonNull;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlin.Unit;
import kotlin.coroutines.Continuation;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class ToolUsageDao_Impl implements ToolUsageDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<ToolUsageEventEntity> __insertionAdapterOfToolUsageEventEntity;

  public ToolUsageDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfToolUsageEventEntity = new EntityInsertionAdapter<ToolUsageEventEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR ABORT INTO `tool_usage_events` (`id`,`taskId`,`threadId`,`projectId`,`agentId`,`toolId`,`argsJson`,`durationMs`,`success`,`error`,`createdAt`) VALUES (nullif(?, 0),?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final ToolUsageEventEntity entity) {
        statement.bindLong(1, entity.getId());
        statement.bindString(2, entity.getTaskId());
        statement.bindString(3, entity.getThreadId());
        statement.bindString(4, entity.getProjectId());
        statement.bindString(5, entity.getAgentId());
        statement.bindString(6, entity.getToolId());
        statement.bindString(7, entity.getArgsJson());
        statement.bindLong(8, entity.getDurationMs());
        final int _tmp = entity.getSuccess() ? 1 : 0;
        statement.bindLong(9, _tmp);
        if (entity.getError() == null) {
          statement.bindNull(10);
        } else {
          statement.bindString(10, entity.getError());
        }
        statement.bindLong(11, entity.getCreatedAt());
      }
    };
  }

  @Override
  public Object insert(final ToolUsageEventEntity event,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfToolUsageEventEntity.insert(event);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
