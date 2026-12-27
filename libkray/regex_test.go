package libkray

import "testing"

func TestValidRegex(t *testing.T) {
	if !ValidRegex(`^server[0-9]{1,3}\.test$`) || ValidRegex("[") || ValidRegex("(?=foo)") || ValidRegex("") {
		t.Fatal("unexpected routing regexp validation")
	}
}
