package com.glitchcraft.likecounter;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostLikeService {
    private final JdbcClient jdbcClient;

    public PostLikeService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Transactional(readOnly = true)
    public Optional<PostResponse> getPost(String postId) {
        return jdbcClient.sql("SELECT id, title, like_count FROM posts WHERE id = :postId")
                .param("postId", postId)
                .query((rs, rowNum) -> new PostResponse(
                        rs.getString("id"),
                        rs.getString("title"),
                        rs.getInt("like_count")
                ))
                .optional();
    }

    public LikeResponse likePost(String postId, String userId) {

        try {
            int rowsAffected = jdbcClient.sql("""
                            WITH inserted AS (INSERT INTO post_likes (post_id, user_id) VALUES (:postId, :userId) ON CONFLICT (post_id, user_id) DO NOTHING RETURNING 1)\s
                                UPDATE posts SET like_count = like_count + 1 WHERE id = :postId AND EXISTS (SELECT 1 FROM inserted);""")
                    .param("postId", postId)
                    .param("userId", userId)
                    .update();

            if(rowsAffected > 0) {
                return new LikeResponse(postId, userId, true, false);
            }
        }
        catch (DataIntegrityViolationException ignored){

        }

        return new LikeResponse(postId, userId, false, false);

    }

    public LikeResponse unlikePost(String postId, String userId) {
        try{
            int rowsAffected = jdbcClient.sql(""" 
                    With deleted as (DELETE FROM post_likes WHERE post_id = :postId AND user_id = :userId Returning 1)\s
                        UPDATE posts SET like_count = like_count - 1 WHERE id = :postId AND EXISTS (Select 1 From deleted);""")
                    .param("postId", postId)
                    .param("userId", userId)
                    .update();

            if(rowsAffected  == 0)
                return new LikeResponse(postId, userId, false, false);
        }
        catch(DataIntegrityViolationException e){
            return new LikeResponse(postId, userId, false, false);
        }


        return new LikeResponse(postId, userId, false, true);
    }
}
