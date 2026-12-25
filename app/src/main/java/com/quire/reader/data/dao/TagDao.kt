package com.quire.reader.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.quire.reader.data.entity.BookTagCrossRef
import com.quire.reader.data.entity.Tag
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tag: Tag): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun link(cross: BookTagCrossRef)

    @Query("DELETE FROM book_tag_cross_ref WHERE book_id = :bookId AND tag_id = :tagId")
    suspend fun unlink(bookId: Long, tagId: Long)

    @Query("DELETE FROM book_tag_cross_ref WHERE book_id = :bookId")
    suspend fun unlinkAllForBook(bookId: Long)

    @Query(
        """
        SELECT tags.* FROM tags
        INNER JOIN book_tag_cross_ref ref ON tags.id = ref.tag_id
        WHERE ref.book_id = :bookId
        ORDER BY tags.name ASC
        """
    )
    fun tagsForBook(bookId: Long): Flow<List<Tag>>

    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeAll(): Flow<List<Tag>>

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteById(id: Long)
}
