package com.aisandbox.data.db;

import android.database.Cursor;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityDeletionOrUpdateAdapter;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.SharedSQLiteStatement;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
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
public final class ThreadDao_Impl implements ThreadDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<ThreadEntity> __insertionAdapterOfThreadEntity;

  private final Converters __converters = new Converters();

  private final EntityDeletionOrUpdateAdapter<ThreadEntity> __deletionAdapterOfThreadEntity;

  private final SharedSQLiteStatement __preparedStmtOfUpdateStatus;

  private final SharedSQLiteStatement __preparedStmtOfUpdateReport;

  private final SharedSQLiteStatement __preparedStmtOfUpdateTitle;

  public ThreadDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfThreadEntity = new EntityInsertionAdapter<ThreadEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `threads` (`id`,`projectId`,`title`,`kind`,`parentThreadId`,`parentMessageId`,`task`,`status`,`report`,`createdAt`,`updatedAt`) VALUES (?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final ThreadEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getProjectId());
        statement.bindString(3, entity.getTitle());
        final String _tmp = __converters.threadKindToString(entity.getKind());
        statement.bindString(4, _tmp);
        if (entity.getParentThreadId() == null) {
          statement.bindNull(5);
        } else {
          statement.bindString(5, entity.getParentThreadId());
        }
        if (entity.getParentMessageId() == null) {
          statement.bindNull(6);
        } else {
          statement.bindString(6, entity.getParentMessageId());
        }
        if (entity.getTask() == null) {
          statement.bindNull(7);
        } else {
          statement.bindString(7, entity.getTask());
        }
        final String _tmp_1 = __converters.threadStatusToString(entity.getStatus());
        statement.bindString(8, _tmp_1);
        if (entity.getReport() == null) {
          statement.bindNull(9);
        } else {
          statement.bindString(9, entity.getReport());
        }
        statement.bindLong(10, entity.getCreatedAt());
        statement.bindLong(11, entity.getUpdatedAt());
      }
    };
    this.__deletionAdapterOfThreadEntity = new EntityDeletionOrUpdateAdapter<ThreadEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "DELETE FROM `threads` WHERE `id` = ?";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final ThreadEntity entity) {
        statement.bindString(1, entity.getId());
      }
    };
    this.__preparedStmtOfUpdateStatus = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE threads SET status = ?, updatedAt = ? WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfUpdateReport = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE threads SET report = ?, updatedAt = ? WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfUpdateTitle = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE threads SET title = ?, updatedAt = ? WHERE id = ?";
        return _query;
      }
    };
  }

  @Override
  public Object insert(final ThreadEntity thread, final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfThreadEntity.insert(thread);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object delete(final ThreadEntity thread, final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __deletionAdapterOfThreadEntity.handle(thread);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object updateStatus(final String id, final ThreadStatus status, final long now,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateStatus.acquire();
        int _argIndex = 1;
        final String _tmp = __converters.threadStatusToString(status);
        _stmt.bindString(_argIndex, _tmp);
        _argIndex = 2;
        _stmt.bindLong(_argIndex, now);
        _argIndex = 3;
        _stmt.bindString(_argIndex, id);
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
          __preparedStmtOfUpdateStatus.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object updateReport(final String id, final String report, final long now,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateReport.acquire();
        int _argIndex = 1;
        _stmt.bindString(_argIndex, report);
        _argIndex = 2;
        _stmt.bindLong(_argIndex, now);
        _argIndex = 3;
        _stmt.bindString(_argIndex, id);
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
          __preparedStmtOfUpdateReport.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object updateTitle(final String id, final String title, final long now,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateTitle.acquire();
        int _argIndex = 1;
        _stmt.bindString(_argIndex, title);
        _argIndex = 2;
        _stmt.bindLong(_argIndex, now);
        _argIndex = 3;
        _stmt.bindString(_argIndex, id);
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
          __preparedStmtOfUpdateTitle.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<ThreadEntity>> observeVisibleForProject(final String projectId) {
    final String _sql = "SELECT * FROM threads WHERE projectId = ? AND kind != 'WORKER' ORDER BY updatedAt DESC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, projectId);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"threads"}, new Callable<List<ThreadEntity>>() {
      @Override
      @NonNull
      public List<ThreadEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfProjectId = CursorUtil.getColumnIndexOrThrow(_cursor, "projectId");
          final int _cursorIndexOfTitle = CursorUtil.getColumnIndexOrThrow(_cursor, "title");
          final int _cursorIndexOfKind = CursorUtil.getColumnIndexOrThrow(_cursor, "kind");
          final int _cursorIndexOfParentThreadId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentThreadId");
          final int _cursorIndexOfParentMessageId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentMessageId");
          final int _cursorIndexOfTask = CursorUtil.getColumnIndexOrThrow(_cursor, "task");
          final int _cursorIndexOfStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "status");
          final int _cursorIndexOfReport = CursorUtil.getColumnIndexOrThrow(_cursor, "report");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final List<ThreadEntity> _result = new ArrayList<ThreadEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final ThreadEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpProjectId;
            _tmpProjectId = _cursor.getString(_cursorIndexOfProjectId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final ThreadKind _tmpKind;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfKind);
            _tmpKind = __converters.stringToThreadKind(_tmp);
            final String _tmpParentThreadId;
            if (_cursor.isNull(_cursorIndexOfParentThreadId)) {
              _tmpParentThreadId = null;
            } else {
              _tmpParentThreadId = _cursor.getString(_cursorIndexOfParentThreadId);
            }
            final String _tmpParentMessageId;
            if (_cursor.isNull(_cursorIndexOfParentMessageId)) {
              _tmpParentMessageId = null;
            } else {
              _tmpParentMessageId = _cursor.getString(_cursorIndexOfParentMessageId);
            }
            final String _tmpTask;
            if (_cursor.isNull(_cursorIndexOfTask)) {
              _tmpTask = null;
            } else {
              _tmpTask = _cursor.getString(_cursorIndexOfTask);
            }
            final ThreadStatus _tmpStatus;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfStatus);
            _tmpStatus = __converters.stringToThreadStatus(_tmp_1);
            final String _tmpReport;
            if (_cursor.isNull(_cursorIndexOfReport)) {
              _tmpReport = null;
            } else {
              _tmpReport = _cursor.getString(_cursorIndexOfReport);
            }
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            _item = new ThreadEntity(_tmpId,_tmpProjectId,_tmpTitle,_tmpKind,_tmpParentThreadId,_tmpParentMessageId,_tmpTask,_tmpStatus,_tmpReport,_tmpCreatedAt,_tmpUpdatedAt);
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
  public Flow<List<ThreadEntity>> observeAllForProject(final String projectId) {
    final String _sql = "SELECT * FROM threads WHERE projectId = ? ORDER BY createdAt ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, projectId);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"threads"}, new Callable<List<ThreadEntity>>() {
      @Override
      @NonNull
      public List<ThreadEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfProjectId = CursorUtil.getColumnIndexOrThrow(_cursor, "projectId");
          final int _cursorIndexOfTitle = CursorUtil.getColumnIndexOrThrow(_cursor, "title");
          final int _cursorIndexOfKind = CursorUtil.getColumnIndexOrThrow(_cursor, "kind");
          final int _cursorIndexOfParentThreadId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentThreadId");
          final int _cursorIndexOfParentMessageId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentMessageId");
          final int _cursorIndexOfTask = CursorUtil.getColumnIndexOrThrow(_cursor, "task");
          final int _cursorIndexOfStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "status");
          final int _cursorIndexOfReport = CursorUtil.getColumnIndexOrThrow(_cursor, "report");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final List<ThreadEntity> _result = new ArrayList<ThreadEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final ThreadEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpProjectId;
            _tmpProjectId = _cursor.getString(_cursorIndexOfProjectId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final ThreadKind _tmpKind;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfKind);
            _tmpKind = __converters.stringToThreadKind(_tmp);
            final String _tmpParentThreadId;
            if (_cursor.isNull(_cursorIndexOfParentThreadId)) {
              _tmpParentThreadId = null;
            } else {
              _tmpParentThreadId = _cursor.getString(_cursorIndexOfParentThreadId);
            }
            final String _tmpParentMessageId;
            if (_cursor.isNull(_cursorIndexOfParentMessageId)) {
              _tmpParentMessageId = null;
            } else {
              _tmpParentMessageId = _cursor.getString(_cursorIndexOfParentMessageId);
            }
            final String _tmpTask;
            if (_cursor.isNull(_cursorIndexOfTask)) {
              _tmpTask = null;
            } else {
              _tmpTask = _cursor.getString(_cursorIndexOfTask);
            }
            final ThreadStatus _tmpStatus;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfStatus);
            _tmpStatus = __converters.stringToThreadStatus(_tmp_1);
            final String _tmpReport;
            if (_cursor.isNull(_cursorIndexOfReport)) {
              _tmpReport = null;
            } else {
              _tmpReport = _cursor.getString(_cursorIndexOfReport);
            }
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            _item = new ThreadEntity(_tmpId,_tmpProjectId,_tmpTitle,_tmpKind,_tmpParentThreadId,_tmpParentMessageId,_tmpTask,_tmpStatus,_tmpReport,_tmpCreatedAt,_tmpUpdatedAt);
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
  public Flow<ThreadEntity> observeById(final String id) {
    final String _sql = "SELECT * FROM threads WHERE id = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, id);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"threads"}, new Callable<ThreadEntity>() {
      @Override
      @Nullable
      public ThreadEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfProjectId = CursorUtil.getColumnIndexOrThrow(_cursor, "projectId");
          final int _cursorIndexOfTitle = CursorUtil.getColumnIndexOrThrow(_cursor, "title");
          final int _cursorIndexOfKind = CursorUtil.getColumnIndexOrThrow(_cursor, "kind");
          final int _cursorIndexOfParentThreadId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentThreadId");
          final int _cursorIndexOfParentMessageId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentMessageId");
          final int _cursorIndexOfTask = CursorUtil.getColumnIndexOrThrow(_cursor, "task");
          final int _cursorIndexOfStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "status");
          final int _cursorIndexOfReport = CursorUtil.getColumnIndexOrThrow(_cursor, "report");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final ThreadEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpProjectId;
            _tmpProjectId = _cursor.getString(_cursorIndexOfProjectId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final ThreadKind _tmpKind;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfKind);
            _tmpKind = __converters.stringToThreadKind(_tmp);
            final String _tmpParentThreadId;
            if (_cursor.isNull(_cursorIndexOfParentThreadId)) {
              _tmpParentThreadId = null;
            } else {
              _tmpParentThreadId = _cursor.getString(_cursorIndexOfParentThreadId);
            }
            final String _tmpParentMessageId;
            if (_cursor.isNull(_cursorIndexOfParentMessageId)) {
              _tmpParentMessageId = null;
            } else {
              _tmpParentMessageId = _cursor.getString(_cursorIndexOfParentMessageId);
            }
            final String _tmpTask;
            if (_cursor.isNull(_cursorIndexOfTask)) {
              _tmpTask = null;
            } else {
              _tmpTask = _cursor.getString(_cursorIndexOfTask);
            }
            final ThreadStatus _tmpStatus;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfStatus);
            _tmpStatus = __converters.stringToThreadStatus(_tmp_1);
            final String _tmpReport;
            if (_cursor.isNull(_cursorIndexOfReport)) {
              _tmpReport = null;
            } else {
              _tmpReport = _cursor.getString(_cursorIndexOfReport);
            }
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            _result = new ThreadEntity(_tmpId,_tmpProjectId,_tmpTitle,_tmpKind,_tmpParentThreadId,_tmpParentMessageId,_tmpTask,_tmpStatus,_tmpReport,_tmpCreatedAt,_tmpUpdatedAt);
          } else {
            _result = null;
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
  public Object getAllForProject(final String projectId,
      final Continuation<? super List<ThreadEntity>> $completion) {
    final String _sql = "SELECT * FROM threads WHERE projectId = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, projectId);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<ThreadEntity>>() {
      @Override
      @NonNull
      public List<ThreadEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfProjectId = CursorUtil.getColumnIndexOrThrow(_cursor, "projectId");
          final int _cursorIndexOfTitle = CursorUtil.getColumnIndexOrThrow(_cursor, "title");
          final int _cursorIndexOfKind = CursorUtil.getColumnIndexOrThrow(_cursor, "kind");
          final int _cursorIndexOfParentThreadId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentThreadId");
          final int _cursorIndexOfParentMessageId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentMessageId");
          final int _cursorIndexOfTask = CursorUtil.getColumnIndexOrThrow(_cursor, "task");
          final int _cursorIndexOfStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "status");
          final int _cursorIndexOfReport = CursorUtil.getColumnIndexOrThrow(_cursor, "report");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final List<ThreadEntity> _result = new ArrayList<ThreadEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final ThreadEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpProjectId;
            _tmpProjectId = _cursor.getString(_cursorIndexOfProjectId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final ThreadKind _tmpKind;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfKind);
            _tmpKind = __converters.stringToThreadKind(_tmp);
            final String _tmpParentThreadId;
            if (_cursor.isNull(_cursorIndexOfParentThreadId)) {
              _tmpParentThreadId = null;
            } else {
              _tmpParentThreadId = _cursor.getString(_cursorIndexOfParentThreadId);
            }
            final String _tmpParentMessageId;
            if (_cursor.isNull(_cursorIndexOfParentMessageId)) {
              _tmpParentMessageId = null;
            } else {
              _tmpParentMessageId = _cursor.getString(_cursorIndexOfParentMessageId);
            }
            final String _tmpTask;
            if (_cursor.isNull(_cursorIndexOfTask)) {
              _tmpTask = null;
            } else {
              _tmpTask = _cursor.getString(_cursorIndexOfTask);
            }
            final ThreadStatus _tmpStatus;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfStatus);
            _tmpStatus = __converters.stringToThreadStatus(_tmp_1);
            final String _tmpReport;
            if (_cursor.isNull(_cursorIndexOfReport)) {
              _tmpReport = null;
            } else {
              _tmpReport = _cursor.getString(_cursorIndexOfReport);
            }
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            _item = new ThreadEntity(_tmpId,_tmpProjectId,_tmpTitle,_tmpKind,_tmpParentThreadId,_tmpParentMessageId,_tmpTask,_tmpStatus,_tmpReport,_tmpCreatedAt,_tmpUpdatedAt);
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
  public Object getById(final String id, final Continuation<? super ThreadEntity> $completion) {
    final String _sql = "SELECT * FROM threads WHERE id = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, id);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<ThreadEntity>() {
      @Override
      @Nullable
      public ThreadEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfProjectId = CursorUtil.getColumnIndexOrThrow(_cursor, "projectId");
          final int _cursorIndexOfTitle = CursorUtil.getColumnIndexOrThrow(_cursor, "title");
          final int _cursorIndexOfKind = CursorUtil.getColumnIndexOrThrow(_cursor, "kind");
          final int _cursorIndexOfParentThreadId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentThreadId");
          final int _cursorIndexOfParentMessageId = CursorUtil.getColumnIndexOrThrow(_cursor, "parentMessageId");
          final int _cursorIndexOfTask = CursorUtil.getColumnIndexOrThrow(_cursor, "task");
          final int _cursorIndexOfStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "status");
          final int _cursorIndexOfReport = CursorUtil.getColumnIndexOrThrow(_cursor, "report");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final ThreadEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpProjectId;
            _tmpProjectId = _cursor.getString(_cursorIndexOfProjectId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final ThreadKind _tmpKind;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfKind);
            _tmpKind = __converters.stringToThreadKind(_tmp);
            final String _tmpParentThreadId;
            if (_cursor.isNull(_cursorIndexOfParentThreadId)) {
              _tmpParentThreadId = null;
            } else {
              _tmpParentThreadId = _cursor.getString(_cursorIndexOfParentThreadId);
            }
            final String _tmpParentMessageId;
            if (_cursor.isNull(_cursorIndexOfParentMessageId)) {
              _tmpParentMessageId = null;
            } else {
              _tmpParentMessageId = _cursor.getString(_cursorIndexOfParentMessageId);
            }
            final String _tmpTask;
            if (_cursor.isNull(_cursorIndexOfTask)) {
              _tmpTask = null;
            } else {
              _tmpTask = _cursor.getString(_cursorIndexOfTask);
            }
            final ThreadStatus _tmpStatus;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfStatus);
            _tmpStatus = __converters.stringToThreadStatus(_tmp_1);
            final String _tmpReport;
            if (_cursor.isNull(_cursorIndexOfReport)) {
              _tmpReport = null;
            } else {
              _tmpReport = _cursor.getString(_cursorIndexOfReport);
            }
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            _result = new ThreadEntity(_tmpId,_tmpProjectId,_tmpTitle,_tmpKind,_tmpParentThreadId,_tmpParentMessageId,_tmpTask,_tmpStatus,_tmpReport,_tmpCreatedAt,_tmpUpdatedAt);
          } else {
            _result = null;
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
