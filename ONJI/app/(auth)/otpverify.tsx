import { ThemedText } from '@/components/ui/ThemedText';
import axiosInstance from '@/lib/api/axiosConfig';
import { secureStorage } from '@/lib/secureStorage';
import { localStorage } from '@/lib/localStorage';
import { getDeviceId } from '@/lib/utils';
import { router, useLocalSearchParams } from 'expo-router';
import React, { useEffect, useRef, useState } from 'react';
import {
  Dimensions,
  Image,
  Keyboard,
  KeyboardAvoidingView,
  Platform,
  ScrollView,
  StatusBar,
  StyleSheet,
  TextInput,
  TouchableOpacity,
  View,
} from 'react-native';

const { width, height } = Dimensions.get('window');

export default function OTPVerification() {
  const { phoneNumber } = useLocalSearchParams<{ phoneNumber: string }>();
  const [otp, setOtp] = useState(['', '', '', '', '', '']);
  const [isError, setIsError] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');
  const [resendDisabled, setResendDisabled] = useState(true);
  const [countdown, setCountdown] = useState(30);
  const [showSuccessMessage, setShowSuccessMessage] = useState(false);
  const [isVerifying, setIsVerifying] = useState(false);
  const sending = useRef(false);
  const verifying = useRef(false);
  const inputRefs = useRef<TextInput[]>([]);
  const [deviceId, setDeviceId] = useState<string | null>(null);

  const normalizedPhoneNumber = phoneNumber?.startsWith('+91') ? phoneNumber : `+91${phoneNumber}`;

  // Countdown timer
  useEffect(() => {
    if (countdown > 0) {
      const timer = setTimeout(() => setCountdown(countdown - 1), 1000);
      return () => clearTimeout(timer);
    } else if (countdown === 0 && resendDisabled) {
      setResendDisabled(false);
    }
  }, [countdown, resendDisabled]);
  // useEffect to get the deviceId
  // ---------------- DEVICE ID ----------------
  useEffect(() => {
    const fetchDeviceId = async () => {
      console.log("📲 Fetching device ID...");

      try {
        const id = await getDeviceId();
        console.log("📲 Device ID raw:", id);

        setDeviceId(id);

        console.log("📲 Device ID state set:", id);
      } catch (err) {
        console.log("❌ Device ID ERROR:", err);
      }
    };

    fetchDeviceId();
  }, []);


  useEffect(() => {
    if (showSuccessMessage) {
      const timer = setTimeout(() => setShowSuccessMessage(false), 3000);
      return () => clearTimeout(timer);
    }
  }, [showSuccessMessage]);



  const handleOtpChange = (value: string, index: number) => {
    if (value.length > 1) return;
    const newOtp = [...otp];
    newOtp[index] = value;
    setOtp(newOtp);

    if (isError) {
      setIsError(false);
      setErrorMessage('');
    }
    if (value && index < 5) {
      inputRefs.current[index + 1]?.focus();
    } else if (value && index === 5) {
      Keyboard.dismiss();
    }
  };

  const handleKeyPress = (key: string, index: number) => {
    if (key === 'Backspace' && !otp[index] && index > 0) {
      inputRefs.current[index - 1]?.focus();
    }
  };

  const isOtpComplete = otp.every((digit) => digit !== '');

  async function handleResendCode() {
    if (resendDisabled || sending.current || verifying.current) return;
    sending.current = true;
    setResendDisabled(true);
    setCountdown(30);
    setShowSuccessMessage(false);
    setIsError(false);
    setErrorMessage('');
    try {
      const { data } = await axiosInstance.post('/api/auth/send-otp', {phoneNumber: normalizedPhoneNumber});
      if (data.status !== 'DELIVERED' || !data.orderId) {
        setIsError(true);
        setErrorMessage(data.message ?? 'Could not send a code.');
        return;
      }
      await secureStorage.setItem('otpSessionId', data.orderId);
      setOtp(['', '', '', '', '', '']);
      setShowSuccessMessage(true);
    } catch {
      setIsError(true);
      setErrorMessage('Could not send a code. Please try again.');
    } finally {
      sending.current = false;
    }
  }

  async function handleContinue() {
    if (verifying.current || sending.current) return;
    if (!isOtpComplete || !deviceId) {
      setIsError(true);
      setErrorMessage(!isOtpComplete ? 'Enter the complete six-digit code.' : 'Could not identify this device. Go back and try again.');
      return;
    }
    verifying.current = true;
    setIsVerifying(true);
    try {
      const orderId = await secureStorage.getItem('otpSessionId');
      if (!orderId) {
        setIsError(true);
        setErrorMessage('No sign-in session. Request another code.');
        return;
      }
      const { data } = await axiosInstance.post('/api/auth/login', {
        phoneNumber: normalizedPhoneNumber, otpNumber: Number(otp.join('')), orderId, deviceId,
      });
      if (!data.jwtToken || !data.userId) throw new Error('Sign-in did not return an account.');
      await secureStorage.setItem('token', data.jwtToken);
      await secureStorage.setItem('jwtToken', data.jwtToken);
      if (data.refreshToken) await secureStorage.setItem('refreshToken', data.refreshToken);
      await secureStorage.setItem('userId', data.userId);
      await secureStorage.setItem('businessId', data.userId);
      await secureStorage.setItem('phoneNumber', data.phoneNumber || normalizedPhoneNumber);
      await secureStorage.removeItem('otpSessionId');
      await localStorage.setItem('userOnboardingStatus', String(data.userOnboardingStatus));
      await localStorage.setItem('userType', data.userType ?? '');
      await secureStorage.removeItem('shopId');
      await secureStorage.removeItem('shopsList');
      if (data.userOnboardingStatus && data.userType === 'SUPPLIER') {
        router.replace('/(supplier)/(tabs)/dashboard');
      } else if (data.userOnboardingStatus && data.userType === 'RETAILER') {
        try {
          const { data: shops } = await axiosInstance.get('/api/shops/RetailerShop/' + encodeURIComponent(data.userId));
          if (Array.isArray(shops) && shops.length) {
            await secureStorage.setItem('shopsList', JSON.stringify(shops));
            await secureStorage.setItem('shopId', shops[0].id);
          }
        } catch {
          // Sign-in remains valid even if the shop list is temporarily unavailable.
        }
        router.replace('/(retailer)/(tabs)/home');
      } else {
        router.replace('/(auth)/personalProfile');
      }
    } catch {
      setIsError(true);
      setErrorMessage('The code could not be verified. Check it or request a new one.');
      setOtp(['', '', '', '', '', '']);
      inputRefs.current[0]?.focus();
    } finally {
      verifying.current = false;
      setIsVerifying(false);
    }
  }

  const handleChangeNumber = () => router.back();

  return (
    <KeyboardAvoidingView
      style={styles.container}
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
    >
      <StatusBar barStyle="dark-content" backgroundColor="#fff" />

      <View style={styles.headerImageContainer}>
        <Image
          source={require('@/assets/images/otp_screen.jpg')}
          style={styles.headerImage}
          resizeMode="cover"
        />
      </View>

      <ScrollView
        contentContainerStyle={styles.scrollContent}
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
      >
        <View style={styles.contentContainer}>
          <View style={styles.iconContainer}>
            <Image
              source={require('@/assets/images/onjilogo.png')}
              style={styles.iconLogo}
              resizeMode="contain"
            />
          </View>
          <ThemedText style={styles.title}>
            Enter the 6 digit code sent on WhatsApp to{'\n'}
            {phoneNumber}
          </ThemedText>


          <View style={styles.otpContainer}>
            {otp.map((digit, index) => (
              <TextInput
                key={index}
                ref={(ref) => {
                  if (ref) inputRefs.current[index] = ref;
                }}
                style={[
                  styles.otpInput,
                  isError && styles.otpInputError,
                  digit && styles.otpInputFilled,
                ]}
                value={digit}
                onChangeText={(value) => handleOtpChange(value, index)}
                onKeyPress={({ nativeEvent }) => handleKeyPress(nativeEvent.key, index)}
                keyboardType="numeric"
                maxLength={1}
                selectTextOnFocus
                textAlign="center"
              />
            ))}
          </View>

          {isError && (
            <ThemedText style={styles.errorText}>{errorMessage}</ThemedText>
          )}
          {showSuccessMessage && (
            <ThemedText style={styles.successText}>New code sent</ThemedText>
          )}

          <View style={styles.actionContainer}>
            <TouchableOpacity
              style={[styles.resendButton, resendDisabled && styles.disabledButton]}
              onPress={() => handleResendCode()}
              disabled={resendDisabled}
            >
              <ThemedText style={[styles.resendText, resendDisabled && styles.disabledText]}>
                {resendDisabled ? `Resend code (${countdown}s)` : 'Resend code'}
              </ThemedText>
            </TouchableOpacity>
            <TouchableOpacity style={styles.changeNumberButton} onPress={handleChangeNumber}>
              <ThemedText style={styles.changeNumberText}>Change mobile number</ThemedText>
            </TouchableOpacity>
          </View>

          <TouchableOpacity
            style={[
              styles.continueButton,
              (!isOtpComplete || isVerifying) && styles.continueButtonDisabled,
            ]}
            onPress={handleContinue}
            disabled={!isOtpComplete || isVerifying}
          >
            <ThemedText
              style={[
                styles.continueText,
                (!isOtpComplete || isVerifying) && styles.continueTextDisabled,
              ]}
            >
              {isVerifying ? 'Verifying...' : 'Continue'}
            </ThemedText>
          </TouchableOpacity>
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: '#fff',
  },
  scrollContent: {
    flexGrow: 1,
  },
  headerImageContainer: {
    height: height * 0.35,
    width: '100%',
  },
  headerImage: {
    width: '100%',
    height: '100%',
  },
  contentContainer: {
    flex: 1,
    paddingHorizontal: 24,
    paddingTop: 30,
    paddingBottom: 34,
    backgroundColor: '#fff',
  },
  iconContainer: {
    alignItems: 'center',
    marginBottom: 24,
  },
  iconLogo: {
    width: 50,
    height: 80,
  },
  title: {
    fontSize: 16,
    fontWeight: '600',
    textAlign: 'center',
    marginBottom: 32,
    color: '#333',
    lineHeight: 22,
    paddingHorizontal: 10,
  },
  otpContainer: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    marginBottom: 32,
    paddingHorizontal: 10,
  },
  otpInput: {
    width: 48,
    height: 56,
    borderWidth: 2,
    borderColor: '#E8E8E8',
    borderRadius: 12,
    textAlign: 'center',
    fontSize: 20,
    fontWeight: '600',
    backgroundColor: '#fff',
    color: '#333',
    textAlignVertical: 'center',
  },
  otpInputFilled: {
    borderColor: '#4CAF50',
  },
  otpInputError: {
    borderColor: '#FF5252',
  },
  errorText: {
    color: '#FF5252',
    textAlign: 'center',
    marginBottom: 16,
    fontSize: 14,
  },
  successText: {
    color: '#4CAF50',
    textAlign: 'center',
    marginBottom: 16,
    fontSize: 14,
    fontWeight: '500',
  },
  actionContainer: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: 48,
    paddingHorizontal: 8,
  },
  resendButton: {
    paddingVertical: 12,
    paddingHorizontal: 20,
    borderRadius: 25,
    borderWidth: 1,
    borderColor: '#DCD0FF',
    backgroundColor: 'transparent',
    alignItems: 'center',
    justifyContent: 'center',
  },
  resendText: {
    color: '#8E24AA',
    fontSize: 14,
    fontWeight: '500',
    textAlign: 'center',
  },
  changeNumberButton: {
    paddingVertical: 12,
    paddingHorizontal: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  changeNumberText: {
    color: '#2196F3',
    fontSize: 14,
    fontWeight: '500',
    textAlign: 'center',
  },
  disabledButton: {
    backgroundColor: '#8E24AA',
    borderColor: '#8E24AA',
  },
  disabledText: {
    color: '#FFFFFF',
  },
  continueButton: {
    backgroundColor: '#4CAF50',
    borderRadius: 12,
    paddingVertical: 16,
    alignItems: 'center',
    justifyContent: 'center',
    marginHorizontal: 8,
    marginTop: 'auto',
    marginBottom: 0,
  },
  continueButtonDisabled: {
    backgroundColor: '#E0E0E0',
  },
  continueText: {
    color: '#fff',
    fontSize: 16,
    fontWeight: '600',
    letterSpacing: 0.5,
    textAlign: 'center',
  },
  continueTextDisabled: {
    color: '#999',
  },
});
