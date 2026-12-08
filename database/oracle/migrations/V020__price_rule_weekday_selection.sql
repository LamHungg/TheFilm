-- Allow a ticket price rule to apply to more than one weekday.
-- Existing single-weekday values remain in price_rule.weekday_no for compatibility.
CREATE TABLE price_rule_weekday (
    price_rule_id NUMBER(19) NOT NULL,
    weekday_no    NUMBER(1) NOT NULL,
    CONSTRAINT pk_price_rule_weekday PRIMARY KEY (price_rule_id, weekday_no),
    CONSTRAINT fk_price_rule_weekday_rule FOREIGN KEY (price_rule_id)
        REFERENCES price_rule (price_rule_id) ON DELETE CASCADE,
    CONSTRAINT ck_price_rule_weekday_value CHECK (weekday_no BETWEEN 1 AND 7)
);
