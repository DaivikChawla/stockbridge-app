"""Unit tests for direct WhatsApp OTP routing to registered non-demo users."""
from app.api.auth import otp_recipient


def test_real_registered_user_gets_direct_otp():
    assert otp_recipient("+919876543210", "+919111111111", is_registered_real_user=True) == "+919876543210"


def test_demo_and_unregistered_phones_fall_back_to_demo_to():
    assert otp_recipient("+919000000101", "+919111111111", is_registered_real_user=True) == "+919111111111"
    assert otp_recipient("+919876543210", "+919111111111", is_registered_real_user=False) == "+919111111111"
