package com.quire.reader.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.quire.reader.data.dao.BookDao
import com.quire.reader.data.dao.SessionDao
import com.quire.reader.data.dao.TagDao
import com.quire.reader.data.entity.Book
import com.quire.reader.data.entity.BookTagCrossRef
import com.quire.reader.data.entity.ReadingSession
import com.quire.reader.data.entity.Tag

@Database(
    entities = [
        Book::class,
        ReadingSession::class,
        Tag::class,
        BookTagCrossRef::class
    ],
    version = 1,
    exportSchema = false
)
abstract class QuireDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun sessionDao(): SessionDao
    abstract fun tagDao(): TagDao
}
