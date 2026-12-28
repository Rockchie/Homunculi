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
public final class ProviderConfigDao_Impl implements ProviderConfigDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<ProviderConfigEntity> __insertionAdapterOfProviderConfigEntity;

  private final EntityDeletionOrUpdateAdapter<ProviderConfigEntity> __deletionAdapterOfProviderConfigEntity;

  public ProviderConfigDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfProviderConfigEntity = new EntityInsertionAdapter<ProviderConfigEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `providers` (`id`,`displayName`,`providerType`,`baseUrl`,`apiKeyRef`,`defaultModel`,`extraHeadersJson`,`enabled`,`createdAt`) VALUES (?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final ProviderConfigEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getDisplayName());
        statement.bindString(3, entity.getProviderType());
        statement.bindString(4, entity.getBaseUrl());
        statement.bindString(5, entity.getApiKeyRef());
        statement.bindString(6, entity.getDefaultModel());
        if (entity.getExtraHeadersJson() == null) {
          statement.bindNull(7);
        } else {
          statement.bindString(7, entity.getExtraHeadersJson());
        }
        final int _tmp = entity.getEnabled() ? 1 : 0;
        statement.bindLong(8, _tmp);
        statement.bindLong(9, entity.getCreatedAt());
      }
    };
    this.__deletionAdapterOfProviderConfigEntity = new EntityDeletionOrUpdateAdapter<ProviderConfigEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "DELETE FROM `providers` WHERE `id` = ?";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final ProviderConfigEntity entity) {
        statement.bindString(1, entity.getId());
      }
    };
  }

  @Override
  public Object insert(final ProviderConfigEntity provider,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfProviderConfigEntity.insert(provider);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object delete(final ProviderConfigEntity provider,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __deletionAdapterOfProviderConfigEntity.handle(provider);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<ProviderConfigEntity>> observeAll() {
    final String _sql = "SELECT * FROM providers ORDER BY displayName ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"providers"}, new Callable<List<ProviderConfigEntity>>() {
      @Override
      @NonNull
      public List<ProviderConfigEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfDisplayName = CursorUtil.getColumnIndexOrThrow(_cursor, "displayName");
          final int _cursorIndexOfProviderType = CursorUtil.getColumnIndexOrThrow(_cursor, "providerType");
          final int _cursorIndexOfBaseUrl = CursorUtil.getColumnIndexOrThrow(_cursor, "baseUrl");
          final int _cursorIndexOfApiKeyRef = CursorUtil.getColumnIndexOrThrow(_cursor, "apiKeyRef");
          final int _cursorIndexOfDefaultModel = CursorUtil.getColumnIndexOrThrow(_cursor, "defaultModel");
          final int _cursorIndexOfExtraHeadersJson = CursorUtil.getColumnIndexOrThrow(_cursor, "extraHeadersJson");
          final int _cursorIndexOfEnabled = CursorUtil.getColumnIndexOrThrow(_cursor, "enabled");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final List<ProviderConfigEntity> _result = new ArrayList<ProviderConfigEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final ProviderConfigEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpDisplayName;
            _tmpDisplayName = _cursor.getString(_cursorIndexOfDisplayName);
            final String _tmpProviderType;
            _tmpProviderType = _cursor.getString(_cursorIndexOfProviderType);
            final String _tmpBaseUrl;
            _tmpBaseUrl = _cursor.getString(_cursorIndexOfBaseUrl);
            final String _tmpApiKeyRef;
            _tmpApiKeyRef = _cursor.getString(_cursorIndexOfApiKeyRef);
            final String _tmpDefaultModel;
            _tmpDefaultModel = _cursor.getString(_cursorIndexOfDefaultModel);
            final String _tmpExtraHeadersJson;
            if (_cursor.isNull(_cursorIndexOfExtraHeadersJson)) {
              _tmpExtraHeadersJson = null;
            } else {
              _tmpExtraHeadersJson = _cursor.getString(_cursorIndexOfExtraHeadersJson);
            }
            final boolean _tmpEnabled;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfEnabled);
            _tmpEnabled = _tmp != 0;
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _item = new ProviderConfigEntity(_tmpId,_tmpDisplayName,_tmpProviderType,_tmpBaseUrl,_tmpApiKeyRef,_tmpDefaultModel,_tmpExtraHeadersJson,_tmpEnabled,_tmpCreatedAt);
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
  public Object getById(final String id,
      final Continuation<? super ProviderConfigEntity> $completion) {
    final String _sql = "SELECT * FROM providers WHERE id = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, id);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<ProviderConfigEntity>() {
      @Override
      @Nullable
      public ProviderConfigEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfDisplayName = CursorUtil.getColumnIndexOrThrow(_cursor, "displayName");
          final int _cursorIndexOfProviderType = CursorUtil.getColumnIndexOrThrow(_cursor, "providerType");
          final int _cursorIndexOfBaseUrl = CursorUtil.getColumnIndexOrThrow(_cursor, "baseUrl");
          final int _cursorIndexOfApiKeyRef = CursorUtil.getColumnIndexOrThrow(_cursor, "apiKeyRef");
          final int _cursorIndexOfDefaultModel = CursorUtil.getColumnIndexOrThrow(_cursor, "defaultModel");
          final int _cursorIndexOfExtraHeadersJson = CursorUtil.getColumnIndexOrThrow(_cursor, "extraHeadersJson");
          final int _cursorIndexOfEnabled = CursorUtil.getColumnIndexOrThrow(_cursor, "enabled");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final ProviderConfigEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpDisplayName;
            _tmpDisplayName = _cursor.getString(_cursorIndexOfDisplayName);
            final String _tmpProviderType;
            _tmpProviderType = _cursor.getString(_cursorIndexOfProviderType);
            final String _tmpBaseUrl;
            _tmpBaseUrl = _cursor.getString(_cursorIndexOfBaseUrl);
            final String _tmpApiKeyRef;
            _tmpApiKeyRef = _cursor.getString(_cursorIndexOfApiKeyRef);
            final String _tmpDefaultModel;
            _tmpDefaultModel = _cursor.getString(_cursorIndexOfDefaultModel);
            final String _tmpExtraHeadersJson;
            if (_cursor.isNull(_cursorIndexOfExtraHeadersJson)) {
              _tmpExtraHeadersJson = null;
            } else {
              _tmpExtraHeadersJson = _cursor.getString(_cursorIndexOfExtraHeadersJson);
            }
            final boolean _tmpEnabled;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfEnabled);
            _tmpEnabled = _tmp != 0;
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _result = new ProviderConfigEntity(_tmpId,_tmpDisplayName,_tmpProviderType,_tmpBaseUrl,_tmpApiKeyRef,_tmpDefaultModel,_tmpExtraHeadersJson,_tmpEnabled,_tmpCreatedAt);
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
