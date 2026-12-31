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
import java.lang.Float;
import java.lang.Integer;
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
public final class AgentDao_Impl implements AgentDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<AgentEntity> __insertionAdapterOfAgentEntity;

  private final EntityDeletionOrUpdateAdapter<AgentEntity> __deletionAdapterOfAgentEntity;

  public AgentDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfAgentEntity = new EntityInsertionAdapter<AgentEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `agents` (`id`,`name`,`providerId`,`model`,`systemPrompt`,`temperature`,`allowedCapabilitiesJson`,`contextLimit`,`maxTurns`,`isDefault`,`createdAt`) VALUES (?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final AgentEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getName());
        statement.bindString(3, entity.getProviderId());
        statement.bindString(4, entity.getModel());
        statement.bindString(5, entity.getSystemPrompt());
        if (entity.getTemperature() == null) {
          statement.bindNull(6);
        } else {
          statement.bindDouble(6, entity.getTemperature());
        }
        statement.bindString(7, entity.getAllowedCapabilitiesJson());
        if (entity.getContextLimit() == null) {
          statement.bindNull(8);
        } else {
          statement.bindLong(8, entity.getContextLimit());
        }
        statement.bindLong(9, entity.getMaxTurns());
        final int _tmp = entity.isDefault() ? 1 : 0;
        statement.bindLong(10, _tmp);
        statement.bindLong(11, entity.getCreatedAt());
      }
    };
    this.__deletionAdapterOfAgentEntity = new EntityDeletionOrUpdateAdapter<AgentEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "DELETE FROM `agents` WHERE `id` = ?";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final AgentEntity entity) {
        statement.bindString(1, entity.getId());
      }
    };
  }

  @Override
  public Object insert(final AgentEntity agent, final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfAgentEntity.insert(agent);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object delete(final AgentEntity agent, final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __deletionAdapterOfAgentEntity.handle(agent);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<AgentEntity>> observeAll() {
    final String _sql = "SELECT * FROM agents ORDER BY name ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"agents"}, new Callable<List<AgentEntity>>() {
      @Override
      @NonNull
      public List<AgentEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfName = CursorUtil.getColumnIndexOrThrow(_cursor, "name");
          final int _cursorIndexOfProviderId = CursorUtil.getColumnIndexOrThrow(_cursor, "providerId");
          final int _cursorIndexOfModel = CursorUtil.getColumnIndexOrThrow(_cursor, "model");
          final int _cursorIndexOfSystemPrompt = CursorUtil.getColumnIndexOrThrow(_cursor, "systemPrompt");
          final int _cursorIndexOfTemperature = CursorUtil.getColumnIndexOrThrow(_cursor, "temperature");
          final int _cursorIndexOfAllowedCapabilitiesJson = CursorUtil.getColumnIndexOrThrow(_cursor, "allowedCapabilitiesJson");
          final int _cursorIndexOfContextLimit = CursorUtil.getColumnIndexOrThrow(_cursor, "contextLimit");
          final int _cursorIndexOfMaxTurns = CursorUtil.getColumnIndexOrThrow(_cursor, "maxTurns");
          final int _cursorIndexOfIsDefault = CursorUtil.getColumnIndexOrThrow(_cursor, "isDefault");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final List<AgentEntity> _result = new ArrayList<AgentEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final AgentEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpName;
            _tmpName = _cursor.getString(_cursorIndexOfName);
            final String _tmpProviderId;
            _tmpProviderId = _cursor.getString(_cursorIndexOfProviderId);
            final String _tmpModel;
            _tmpModel = _cursor.getString(_cursorIndexOfModel);
            final String _tmpSystemPrompt;
            _tmpSystemPrompt = _cursor.getString(_cursorIndexOfSystemPrompt);
            final Float _tmpTemperature;
            if (_cursor.isNull(_cursorIndexOfTemperature)) {
              _tmpTemperature = null;
            } else {
              _tmpTemperature = _cursor.getFloat(_cursorIndexOfTemperature);
            }
            final String _tmpAllowedCapabilitiesJson;
            _tmpAllowedCapabilitiesJson = _cursor.getString(_cursorIndexOfAllowedCapabilitiesJson);
            final Integer _tmpContextLimit;
            if (_cursor.isNull(_cursorIndexOfContextLimit)) {
              _tmpContextLimit = null;
            } else {
              _tmpContextLimit = _cursor.getInt(_cursorIndexOfContextLimit);
            }
            final int _tmpMaxTurns;
            _tmpMaxTurns = _cursor.getInt(_cursorIndexOfMaxTurns);
            final boolean _tmpIsDefault;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsDefault);
            _tmpIsDefault = _tmp != 0;
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _item = new AgentEntity(_tmpId,_tmpName,_tmpProviderId,_tmpModel,_tmpSystemPrompt,_tmpTemperature,_tmpAllowedCapabilitiesJson,_tmpContextLimit,_tmpMaxTurns,_tmpIsDefault,_tmpCreatedAt);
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
  public Object getAllOnce(final Continuation<? super List<AgentEntity>> $completion) {
    final String _sql = "SELECT * FROM agents";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<AgentEntity>>() {
      @Override
      @NonNull
      public List<AgentEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfName = CursorUtil.getColumnIndexOrThrow(_cursor, "name");
          final int _cursorIndexOfProviderId = CursorUtil.getColumnIndexOrThrow(_cursor, "providerId");
          final int _cursorIndexOfModel = CursorUtil.getColumnIndexOrThrow(_cursor, "model");
          final int _cursorIndexOfSystemPrompt = CursorUtil.getColumnIndexOrThrow(_cursor, "systemPrompt");
          final int _cursorIndexOfTemperature = CursorUtil.getColumnIndexOrThrow(_cursor, "temperature");
          final int _cursorIndexOfAllowedCapabilitiesJson = CursorUtil.getColumnIndexOrThrow(_cursor, "allowedCapabilitiesJson");
          final int _cursorIndexOfContextLimit = CursorUtil.getColumnIndexOrThrow(_cursor, "contextLimit");
          final int _cursorIndexOfMaxTurns = CursorUtil.getColumnIndexOrThrow(_cursor, "maxTurns");
          final int _cursorIndexOfIsDefault = CursorUtil.getColumnIndexOrThrow(_cursor, "isDefault");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final List<AgentEntity> _result = new ArrayList<AgentEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final AgentEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpName;
            _tmpName = _cursor.getString(_cursorIndexOfName);
            final String _tmpProviderId;
            _tmpProviderId = _cursor.getString(_cursorIndexOfProviderId);
            final String _tmpModel;
            _tmpModel = _cursor.getString(_cursorIndexOfModel);
            final String _tmpSystemPrompt;
            _tmpSystemPrompt = _cursor.getString(_cursorIndexOfSystemPrompt);
            final Float _tmpTemperature;
            if (_cursor.isNull(_cursorIndexOfTemperature)) {
              _tmpTemperature = null;
            } else {
              _tmpTemperature = _cursor.getFloat(_cursorIndexOfTemperature);
            }
            final String _tmpAllowedCapabilitiesJson;
            _tmpAllowedCapabilitiesJson = _cursor.getString(_cursorIndexOfAllowedCapabilitiesJson);
            final Integer _tmpContextLimit;
            if (_cursor.isNull(_cursorIndexOfContextLimit)) {
              _tmpContextLimit = null;
            } else {
              _tmpContextLimit = _cursor.getInt(_cursorIndexOfContextLimit);
            }
            final int _tmpMaxTurns;
            _tmpMaxTurns = _cursor.getInt(_cursorIndexOfMaxTurns);
            final boolean _tmpIsDefault;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsDefault);
            _tmpIsDefault = _tmp != 0;
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _item = new AgentEntity(_tmpId,_tmpName,_tmpProviderId,_tmpModel,_tmpSystemPrompt,_tmpTemperature,_tmpAllowedCapabilitiesJson,_tmpContextLimit,_tmpMaxTurns,_tmpIsDefault,_tmpCreatedAt);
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
  public Object getById(final String id, final Continuation<? super AgentEntity> $completion) {
    final String _sql = "SELECT * FROM agents WHERE id = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, id);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<AgentEntity>() {
      @Override
      @Nullable
      public AgentEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfName = CursorUtil.getColumnIndexOrThrow(_cursor, "name");
          final int _cursorIndexOfProviderId = CursorUtil.getColumnIndexOrThrow(_cursor, "providerId");
          final int _cursorIndexOfModel = CursorUtil.getColumnIndexOrThrow(_cursor, "model");
          final int _cursorIndexOfSystemPrompt = CursorUtil.getColumnIndexOrThrow(_cursor, "systemPrompt");
          final int _cursorIndexOfTemperature = CursorUtil.getColumnIndexOrThrow(_cursor, "temperature");
          final int _cursorIndexOfAllowedCapabilitiesJson = CursorUtil.getColumnIndexOrThrow(_cursor, "allowedCapabilitiesJson");
          final int _cursorIndexOfContextLimit = CursorUtil.getColumnIndexOrThrow(_cursor, "contextLimit");
          final int _cursorIndexOfMaxTurns = CursorUtil.getColumnIndexOrThrow(_cursor, "maxTurns");
          final int _cursorIndexOfIsDefault = CursorUtil.getColumnIndexOrThrow(_cursor, "isDefault");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final AgentEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpName;
            _tmpName = _cursor.getString(_cursorIndexOfName);
            final String _tmpProviderId;
            _tmpProviderId = _cursor.getString(_cursorIndexOfProviderId);
            final String _tmpModel;
            _tmpModel = _cursor.getString(_cursorIndexOfModel);
            final String _tmpSystemPrompt;
            _tmpSystemPrompt = _cursor.getString(_cursorIndexOfSystemPrompt);
            final Float _tmpTemperature;
            if (_cursor.isNull(_cursorIndexOfTemperature)) {
              _tmpTemperature = null;
            } else {
              _tmpTemperature = _cursor.getFloat(_cursorIndexOfTemperature);
            }
            final String _tmpAllowedCapabilitiesJson;
            _tmpAllowedCapabilitiesJson = _cursor.getString(_cursorIndexOfAllowedCapabilitiesJson);
            final Integer _tmpContextLimit;
            if (_cursor.isNull(_cursorIndexOfContextLimit)) {
              _tmpContextLimit = null;
            } else {
              _tmpContextLimit = _cursor.getInt(_cursorIndexOfContextLimit);
            }
            final int _tmpMaxTurns;
            _tmpMaxTurns = _cursor.getInt(_cursorIndexOfMaxTurns);
            final boolean _tmpIsDefault;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsDefault);
            _tmpIsDefault = _tmp != 0;
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _result = new AgentEntity(_tmpId,_tmpName,_tmpProviderId,_tmpModel,_tmpSystemPrompt,_tmpTemperature,_tmpAllowedCapabilitiesJson,_tmpContextLimit,_tmpMaxTurns,_tmpIsDefault,_tmpCreatedAt);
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

  @Override
  public Object getDefault(final Continuation<? super AgentEntity> $completion) {
    final String _sql = "SELECT * FROM agents WHERE isDefault = 1 LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<AgentEntity>() {
      @Override
      @Nullable
      public AgentEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfName = CursorUtil.getColumnIndexOrThrow(_cursor, "name");
          final int _cursorIndexOfProviderId = CursorUtil.getColumnIndexOrThrow(_cursor, "providerId");
          final int _cursorIndexOfModel = CursorUtil.getColumnIndexOrThrow(_cursor, "model");
          final int _cursorIndexOfSystemPrompt = CursorUtil.getColumnIndexOrThrow(_cursor, "systemPrompt");
          final int _cursorIndexOfTemperature = CursorUtil.getColumnIndexOrThrow(_cursor, "temperature");
          final int _cursorIndexOfAllowedCapabilitiesJson = CursorUtil.getColumnIndexOrThrow(_cursor, "allowedCapabilitiesJson");
          final int _cursorIndexOfContextLimit = CursorUtil.getColumnIndexOrThrow(_cursor, "contextLimit");
          final int _cursorIndexOfMaxTurns = CursorUtil.getColumnIndexOrThrow(_cursor, "maxTurns");
          final int _cursorIndexOfIsDefault = CursorUtil.getColumnIndexOrThrow(_cursor, "isDefault");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final AgentEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpName;
            _tmpName = _cursor.getString(_cursorIndexOfName);
            final String _tmpProviderId;
            _tmpProviderId = _cursor.getString(_cursorIndexOfProviderId);
            final String _tmpModel;
            _tmpModel = _cursor.getString(_cursorIndexOfModel);
            final String _tmpSystemPrompt;
            _tmpSystemPrompt = _cursor.getString(_cursorIndexOfSystemPrompt);
            final Float _tmpTemperature;
            if (_cursor.isNull(_cursorIndexOfTemperature)) {
              _tmpTemperature = null;
            } else {
              _tmpTemperature = _cursor.getFloat(_cursorIndexOfTemperature);
            }
            final String _tmpAllowedCapabilitiesJson;
            _tmpAllowedCapabilitiesJson = _cursor.getString(_cursorIndexOfAllowedCapabilitiesJson);
            final Integer _tmpContextLimit;
            if (_cursor.isNull(_cursorIndexOfContextLimit)) {
              _tmpContextLimit = null;
            } else {
              _tmpContextLimit = _cursor.getInt(_cursorIndexOfContextLimit);
            }
            final int _tmpMaxTurns;
            _tmpMaxTurns = _cursor.getInt(_cursorIndexOfMaxTurns);
            final boolean _tmpIsDefault;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsDefault);
            _tmpIsDefault = _tmp != 0;
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _result = new AgentEntity(_tmpId,_tmpName,_tmpProviderId,_tmpModel,_tmpSystemPrompt,_tmpTemperature,_tmpAllowedCapabilitiesJson,_tmpContextLimit,_tmpMaxTurns,_tmpIsDefault,_tmpCreatedAt);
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
