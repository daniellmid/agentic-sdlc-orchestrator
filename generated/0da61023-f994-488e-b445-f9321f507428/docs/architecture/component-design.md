# URL Shortener Performance Optimization - Component Design

## System Overview
Enhanced URL shortener with layered caching and optimized data access patterns.

## Component Architecture

### 1. Caching Layer
**Component**: `CacheManager`
- **Technology**: Spring Cache with Caffeine (in-memory)
- **Responsibility**: Cache frequently accessed short code mappings
- **Configuration**: 
  - Max size: 10,000 entries
  - TTL: 1 hour
  - Eviction: LRU
- **Cache Keys**: shortCode -> URL mapping

### 2. Repository Layer Enhancement
**Component**: `UrlMappingRepository`
- **Optimization**: Add database index on `short_code` column (unique)
- **Query optimization**: Use Spring Data JPA derived queries
- **Connection pool**: HikariCP with optimized settings
  - Max pool size: 10
  - Min idle: 2
  - Connection timeout: 30s

### 3. Service Layer
**Component**: `UrlShortenerService`
- **Read Path**: Cache-aside pattern for GET operations
  1. Check cache
  2. On miss, query database
  3. Populate cache
- **Write Path**: Write-through for POST operations
  1. Persist to database
  2. Invalidate/update cache entry

### 4. Async Analytics (Optional)
**Component**: `AnalyticsService`
- **Technology**: Spring @Async with thread pool
- **Responsibility**: Record access metrics without blocking redirect
- **Configuration**: Separate thread pool (core: 2, max: 5)

## Data Flow

### Read Path (GET /{shortCode})
```
Controller -> CacheManager (hit?) -> Return cached URL
              ↓ (miss)
           Repository -> Database -> Cache update -> Return URL
```

### Write Path (POST /shorten)
```
Controller -> Service -> Repository -> Database
                      -> Cache invalidation
```

## Database Schema Optimization
```sql
CREATE TABLE url_mapping (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  short_code VARCHAR(10) UNIQUE NOT NULL,
  original_url VARCHAR(2048) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  access_count BIGINT DEFAULT 0
);

CREATE UNIQUE INDEX idx_short_code ON url_mapping(short_code);
```

## Performance Targets (Pending Validation)
- GET /{shortCode}: < 50ms p95 (from cache: < 5ms)
- POST /shorten: < 100ms p95
- Throughput: 500 rps sustained

## Monitoring Points
- Cache hit ratio (target: > 80%)
- Database query latency
- Thread pool utilization
- JVM heap usage