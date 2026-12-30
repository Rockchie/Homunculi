package com.aisandbox.data.db;

import android.database.Cursor;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.SharedSQLiteStatement;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Long;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlinx.coroutines.flow.Flow;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class MessageDao_Impl implements MessageDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<MessageEntity> __insertionAdapterOfMessageEntity;

  private final SharedSQLiteStatement __preparedStmtOfDeleteOversizedMessages;

  private final SharedSQLiteStatement __preparedStmtOfClearHugeToolCalls;

  private final SharedSQLiteStatement __preparedStmtOfDeleteOrphanToolMessages;

  public MessageDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfMessageEntity = new EntityInsertionAdapter<MessageEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `messages` (`id`,`threadId`,`role`,`content`,`reasoning`,`toolCallId`,`toolCallsJson`,`parentMessageId`,`taskId`,`seq`,`createdAt`) VALUES (?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final MessageEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getThreadId());
        statement.bindString(3, entity.getRole());
        if (entity.getContent() == null) {
          statement.bindNull(4);
        } else {
          statement.bindString(4, entity.getContent());
        }
        if (entity.getReasoning() == null) {
          statement.bindNull(5);
        } else {
          statement.bindString(5, entity.getReasoning());
        }
        if (entity.getToolCallId() == null) {
          statement.bindNull(6);
        } else {
          statement.bindString(6, entity.getToolCallId());
        }
        if (entity.getToolCallsJson() == null) {
          statement.bindNull(7);
        } else {
          statement.bindString(7, entity.getToolCallsJson());
        }
        if (entity.getParentMessageId() == null) {
          statement.bindNull(8);
        } else {
          statement.bindString(8, entity.getParentMessageId());
        }
        if (entity.getTaskId() == null) {
          statement.bindNull(9);
        } else {
          statement.bindString(9, entity.getTaskId());
        }
        statement.bindLong(10, entity.getSeq());
        statement.bindLong(11, entity.getCreatedAt());
      }
    };
    this.__preparedStmtOfDeleteOversizedMessages = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM messages WHERE content IS NOT NULL AND length(content) > 500000";
        return _query;
      }
    };
    this.__preparedStmtOfClearHugeToolCalls = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE messages SET toolCallsJson = NULL WHERE toolCallsJson IS NOT NULL AND length(toolCallsJson) > 200000";
        return _query;
      }
    };
    this.__preparedStmtOfDeleteOrphanToolMessages = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM messages WHERE role = 'tool' AND parentMessageId IN (SELECT id FROM messages WHERE role = 'assistant' AND toolCallsJson IS NULL)";
        return _query;
      }
    };
  }

  @Override
  public Object insert(final MessageEntity message, final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfMessageEntity.insert(message);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object deleteOversizedMessages(final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfDeleteOversizedMessages.acquire();
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfDeleteOversizedMessages.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object clearHugeToolCalls(final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfClearHugeToolCalls.acquire();
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfClearHugeToolCalls.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object deleteOrphanToolMessages(final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfDeleteOrphanToolMessages.acquire();
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfDeleteOrphanToolMessages.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<MessageEntity>> observeByThread(final String threadId) {
    final String _sql = "SELECT id, threadId, role, substr(content, 1, 8000) AS content, substr(reasoning, 1, 8000) AS reasoning, toolCallId, substr(toolCallsJson, 1, 4000) AS toolCallsJson, parentMessageId, taskId, seq, createdAt FROM messages WHERE threadId = ? ORDER BY seq ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, threadId);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"messages"}, new Callable<List<MessageEntity>>() {
      @Override
      @NonNull
      public List<MessageEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = 0;
          final int _cursorIndexOfThreadId = 1;
          final int _cursorIndexOfRole = 2;
          final int _cursorIndexOfContent = 3;
          final int _cursorIndexOfReasoning = 4;
          final int _cursorIndexOfToolCallId = 5;
          final int _cursorIndexOfToolCallsJson = 6;
          final int _cursorIndexOfParentMessageId = 7;
          final int _cursorIndexOfTaskId = 8;
          final int _cursorIndexOfSeq = 9;
          final int _cursorIndexOfCreatedAt = 10;
          final List<MessageEntity> _result = new ArrayList<MessageEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final MessageEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpThreadId;
            _tmpThreadId = _cursor.getString(_cursorIndexOfThreadId);
            final String _tmpRole;
            _tmpRole = _cursor.getString(_cursorIndexOfRole);
            final String _tmpContent;
            if (_cursor.isNull(_cursorIndexOfContent)) {
              _tmpContent = null;
            } else {
              _tmpContent = _cursor.getString(_cursorIndexOfContent);
            }
            final String _tmpReasoning;
            if (_cursor.isNull(_cursorIndexOfReasoning)) {
              _tmpReasoning = null;
            } else {
              _tmpReasoning = _cursor.getString(_cursorIndexOfReasoning);
            }
            final String _tmpToolCallId;
            if (_cursor.isNull(_cursorIndexOfToolCallId)) {
              _tmpToolCallId = null;
            } else {
              _tmpToolCallId = _cursor.getString(_cursorIndexOfToolCallId);
            }
            final String _tmpToolCallsJson;
            if (_cursor.isNull(_cursorIndexOfToolCallsJson)) {
              _tmpToolCallsJson = null;
            } else {
              _tmpToolCallsJson = _cursor.getString(_cursorIndexOfToolCallsJson);
            }
            final String _tmpParentMessageId;
            if (_cursor.isNull(_cursorIndexOfParentMessageId)) {
              _tmpParentMessageId = null;
            } else {
              _tmpParentMessageId = _cursor.getString(_cursorIndexOfParentMessageId);
            }
            final String _tmpTaskId;
            if (_cursor.isNull(_cursorIndexOfTaskId)) {
              _tmpTaskId = null;
            } else {
              _tmpTaskId = _cursor.getString(_cursorIndexOfTaskId);
            }
            final long _tmpSeq;
            _tmpSeq = _cursor.getLong(_cursorIndexOfSeq);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _item = new MessageEntity(_tmpId,_tmpThreadId,_tmpRole,_tmpContent,_tmpReasoning,_tmpToolCallId,_tmpToolCallsJson,_tmpParentMessageId,_tmpTaskId,_tmpSeq,_tmpCreatedAt);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
        }
      }

      @Override
      protected void finalize() {
        _statement.release();
      }
    });
  }

  @Override
  public Object getByThread(final String threadId,
      final Continuation<? super List<MessageEntity>> $completion) {
    final String _sql = "SELECT id, threadId, role, substr(content, 1, 100000) AS content, substr(reasoning, 1, 100000) AS reasoning, toolCallId, substr(toolCallsJson, 1, 200000) AS toolCallsJson, parentMessageId, taskId, seq, createdAt FROM messages WHERE threadId = ? ORDER BY seq ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, threadId);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<MessageEntity>>() {
      @Override
      @NonNull
      public List<MessageEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = 0;
          final int _cursorIndexOfThreadId = 1;
          final int _cursorIndexOfRole = 2;
          final int _cursorIndexOfContent = 3;
          final int _cursorIndexOfReasoning = 4;
          final int _cursorIndexOfToolCallId = 5;
          final int _cursorIndexOfToolCallsJson = 6;
          final int _cursorIndexOfParentMessageId = 7;
          final int _cursorIndexOfTaskId = 8;
          final int _cursorIndexOfSeq = 9;
          final int _cursorIndexOfCreatedAt = 10;
          final List<MessageEntity> _result = new ArrayList<MessageEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final MessageEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpThreadId;
            _tmpThreadId = _cursor.getString(_cursorIndexOfThreadId);
            final String _tmpRole;
            _tmpRole = _cursor.getString(_cursorIndexOfRole);
            final String _tmpContent;
            if (_cursor.isNull(_cursorIndexOfContent)) {
              _tmpContent = null;
            } else {
              _tmpContent = _cursor.getString(_cursorIndexOfContent);
            }
            final String _tmpReasoning;
            if (_cursor.isNull(_cursorIndexOfReasoning)) {
              _tmpReasoning = null;
            } else {
              _tmpReasoning = _cursor.getString(_cursorIndexOfReasoning);
            }
            final String _tmpToolCallId;
            if (_cursor.isNull(_cursorIndexOfToolCallId)) {
              _tmpToolCallId = null;
            } else {
              _tmpToolCallId = _cursor.getString(_cursorIndexOfToolCallId);
            }
            final String _tmpToolCallsJson;
            if (_cursor.isNull(_cursorIndexOfToolCallsJson)) {
              _tmpToolCallsJson = null;
            } else {
              _tmpToolCallsJson = _cursor.getString(_cursorIndexOfToolCallsJson);
            }
            final String _tmpParentMessageId;
            if (_cursor.isNull(_cursorIndexOfParentMessageId)) {
              _tmpParentMessageId = null;
            } else {
              _tmpParentMessageId = _cursor.getString(_cursorIndexOfParentMessageId);
            }
            final String _tmpTaskId;
            if (_cursor.isNull(_cursorIndexOfTaskId)) {
              _tmpTaskId = null;
            } else {
              _tmpTaskId = _cursor.getString(_cursorIndexOfTaskId);
            }
            final long _tmpSeq;
            _tmpSeq = _cursor.getLong(_cursorIndexOfSeq);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _item = new MessageEntity(_tmpId,_tmpThreadId,_tmpRole,_tmpContent,_tmpReasoning,_tmpToolCallId,_tmpToolCallsJson,_tmpParentMessageId,_tmpTaskId,_tmpSeq,_tmpCreatedAt);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object nextSeq(final String threadId, final Continuation<? super Long> $completion) {
    final String _sql = "SELECT COALESCE(MAX(seq), 0) + 1 FROM messages WHERE threadId = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, threadId);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<Long>() {
      @Override
      @NonNull
      public Long call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final Long _result;
          if (_cursor.moveToFirst()) {
            final long _tmp;
            _tmp = _cursor.getLong(0);
            _result = _tmp;
          } else {
            _result = 0L;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
