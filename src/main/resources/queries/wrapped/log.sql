SELECT
    received,
    donor_id,
    receiver_id,
    amount,
    channel_id
FROM
    reputation_log
WHERE guild_id = :guild_id
  AND received >= :year_start
  AND received < :year_end
ORDER BY received, message_id;
