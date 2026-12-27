SELECT
    channel_id,
    count(1) FILTER (WHERE amount > 0) AS upvotes,
    count(1) FILTER (WHERE amount < 0) AS downvotes
FROM
    reputation_log
WHERE guild_id = :guild_id
  AND received >= :year_start
  AND received < :year_end
  AND channel_id != 0
GROUP BY channel_id
ORDER BY upvotes DESC, downvotes, channel_id
LIMIT :limit;
