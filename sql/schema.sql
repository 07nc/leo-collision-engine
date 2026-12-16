CREATE DATABASE IF NOT EXISTS leo_db;
USE leo_db;

CREATE TABLE IF NOT EXISTS space_objects (
    norad_id BIGINT PRIMARY KEY,
    object_name VARCHAR(150),
    object_type VARCHAR(30),
    is_synthetic BOOLEAN NOT NULL DEFAULT FALSE,
    INDEX idx_space_object_type (object_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS gp_elements (
    norad_id BIGINT PRIMARY KEY,
    epoch DATETIME(6) NOT NULL,
    mean_motion DOUBLE NOT NULL,
    eccentricity DOUBLE NOT NULL,
    inclination DOUBLE NOT NULL,
    raan DOUBLE NOT NULL,
    arg_perigee DOUBLE NOT NULL,
    mean_anomaly DOUBLE NOT NULL,
    bstar DOUBLE,
    CONSTRAINT fk_gp_elements_space_objects
        FOREIGN KEY (norad_id) REFERENCES space_objects(norad_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
