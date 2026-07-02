# Solution Notes

Use this file for your written explanation.

## Assumptions
1.The postId and userId will be present during the like and unlike handled there absence with very basic error case

2.The scale for read post is quite higher than the scale for post like and unlike. 

3.Read replica should sync with 5s

4.There is a middleware between postgres and application that shards the post_likes and posts table into shard by post_id
This helps us get the data in same shard for both table.

## Changes
Modified the query in likePost and unlikePost to only insert in post_likes and then increment in posts or delete from 
post_likes and then decrement the row from posts. 

The get post only fetches the counter from read replica
Doing the both the queries together since the seperating out can cause counter corruption if one of the thread cannot fully 
execute and system goes out.


## Tests

Added a new test where 100 thread likes and 100 thread dislikes a post by different user. Check if the counter reduces 
less than 0.

Since the like and unlike are now only a single query there is not much to test other that spinning up multiple threads 
and checking if the cases become flaky.

## Scaling Design

With current implementation:

1. Sharding the post_likes and posts table by post_id so that the data for same post are in the same shard. This will help handle
the scale of a single instance multiplied by shard
2. Unless there is a viral post most of the post will likely have thousands in scale for like unlike which when locking 
a post in posts table won't reduce throughput that much
3. Having the counter in posts amd making it read from the replica helps us handle the read dominant workload as we can scale replica
without downtime

## TradeOffs
Read Heavy workload is handled by read replica but writes will be slow especially for a viral post since lock will be added
for updating that row. Plus vaccum job on the table can stall the writes especially if vaccum full runs so sharding can atleast save the 
writes going to other table.


## Future Improvements

Current problems with the implementation for scale
1. For a viral post we might have to lock on a single postid in database for each increment which cannot scale for millions of user
2. Vaccum stall from postgres

Improvements
Instead of doing Postgres a combination of Flink and Mongo or Cassandra can be used.


API-LAYER -> sends data to Kafka, reads the post by querying Mongo Or Cassandra from read replica

Flink application-> reads from kafka partitions it by post_id and stores the counter in state with a ttl of x hrs(Depends on traffic pattern)
Produces bulk updates to another kafka topic every 5s.

A writer consumer-> This writes to cassandra or mongo.

Advantages of this:
1. In case of heavy workload data will not be lost easily since message will live in kafka nad can be replayed
2. The lock contention will be removed since the updates will happen every five seconds with much reduced number of update as they are batched
3. The counter will live in flink state so no need to fetch from DB reducing DB iops.
4. NoSqL database will provide much faster writes due to lack of validation.
5. Kafka and keyBy on post_id will ensure ordering so no race conditions.
5. Flink is built to handle Gbs of state so even if a post get likes from millions of user we can store it in the state

Disadvantages:
1. When the state goes out the query to fetch the data back from mongo will put a heavy toil on the DB.
2. Stateful pipeline increased operational toil. Since state can grow large deployments will take time.





