import {
  AntDesign,
  FontAwesome,
  Ionicons,
  MaterialCommunityIcons,
} from '@expo/vector-icons';
import { router } from 'expo-router';
import React, { useRef } from 'react';
import {
  Animated,
  Easing,
  Image,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from 'react-native';

import { ConnectionStatus } from '../../lib/api/connection';
import { SafeAreaView } from 'react-native-safe-area-context';


export interface INewSupplier {
  id: string;
  businessId?: string;
  businessName: string;
  fullName: string;
  address: string;
  city: string;
  pincode: number;
  contactNumber: string;
  rating: number;
  profilePicture?: string;
  reviews?: number;
}

interface Props {
  supplier: INewSupplier;
  connectionStatus: ConnectionStatus; 
  isFavourite: boolean;
  onConnect: (id: string) => void;
  onToggleFavourite: (id: string) => void;
}

const NewSupplierCard: React.FC<Props> = ({ supplier, connectionStatus, isFavourite, onConnect, onToggleFavourite }) => {  
  if (!supplier) return null;   // ✅ bail out safely if supplier is missing

console.log("Supplier ID:", supplier.id, "Name:", supplier.businessName);

const handlePress = () => {
  if (connectionStatus === 'ACCEPTED') {
    router.push({
      pathname: '/(retailer)/orderSupplierScreen',
      params: {
        supplierId: supplier.id,
        businessId: supplier.businessId,
        supplierName: supplier.businessName,
      },
    });
  } else if (connectionStatus === 'NONE' || connectionStatus === 'REJECTED'|| connectionStatus === 'CANCELLED') {
    // ✅ open ConnectScreen
    router.push({
      pathname: '/(retailer)/connectScreen',
      params: {
        supplierId: supplier.id,
        businessId: supplier.businessId,
      },
    });
  } else if (connectionStatus === 'PENDING' || connectionStatus === 'RECEIVED_PENDING' || connectionStatus === 'UNKNOWN') {
    // ✅ cancel or accept directly
    onConnect(supplier.id);
  }
};

  // Heart animation refs
  const heartScale = useRef(new Animated.Value(1)).current;
  const heartRotation = useRef(new Animated.Value(0)).current;

  // Connect button animation refs
  const connectScale = useRef(new Animated.Value(1)).current;
  const connectBgColor = useRef(new Animated.Value(0)).current;

  const toggleFavorite = () => {
    onToggleFavourite(supplier.id);
    heartScale.setValue(1);
    heartRotation.setValue(0);
    Animated.parallel([
      Animated.spring(heartScale, { toValue: 1.3, friction: 3, useNativeDriver: true }),
      Animated.timing(heartRotation, { toValue: 1, duration: 200, easing: Easing.linear, useNativeDriver: true }),
    ]).start(() => {
      Animated.spring(heartScale, { toValue: 1, friction: 7, useNativeDriver: true }).start();
      heartRotation.setValue(0);
    });
  };

  const handleConnectPressIn = () => {
    Animated.parallel([
      Animated.timing(connectScale, { toValue: 0.92, duration: 100, easing: Easing.linear, useNativeDriver: false }),
      Animated.timing(connectBgColor, { toValue: 1, duration: 100, easing: Easing.linear, useNativeDriver: false }),
    ]).start();
  };

  const handleConnectPressOut = () => {
    Animated.parallel([
      Animated.timing(connectScale, { toValue: 1, duration: 100, easing: Easing.linear, useNativeDriver: false }),
      Animated.timing(connectBgColor, { toValue: 0, duration: 100, easing: Easing.linear, useNativeDriver: false }),
    ]).start();
    
  };

  const handleCancelPress = () => {
    
  };

  const rotateHeart = heartRotation.interpolate({
    inputRange: [0, 1],
    outputRange: ['0deg', '12deg'],
  });

  const interpolatedConnectBg = connectBgColor.interpolate({
    inputRange: [0, 1],
    outputRange: ['white', '#D1FAE5'],
  });

  return (
    <View style={styles.card}>
      
{/* Favourite Button */}
<TouchableOpacity onPress={toggleFavorite} style={styles.favoriteButton} activeOpacity={0.7}>
  <Animated.View style={{ transform: [{ scale: heartScale }, { rotate: rotateHeart }] }}>
    <Ionicons
      name={isFavourite ? 'heart' : 'heart-outline'}
      size={20}
      color={isFavourite ? '#EF4444' : '#9CA3AF'}
    />
  </Animated.View>
</TouchableOpacity>

      {/* Avatar */}
      <View style={styles.avatarContainer}>
        {supplier.profilePicture ? (
          <Image
            source={{ uri: supplier.profilePicture }}
            style={styles.avatar}
            onError={() => {}}
          />
        ) : (
          <Image
            source={require('../../assets/images/fav_avatar.png')}
            style={styles.avatar}
          />
        )}
      </View>

{/* Info */}
<View style={styles.infoContainer}>
  <Text style={styles.name}>{supplier.businessName}</Text>
  <Text style={styles.description} numberOfLines={2}>
    {supplier.fullName}
  </Text>

  {supplier.city && supplier.pincode ? (
    <Text style={styles.location}>{supplier.address},{supplier.city}</Text>
  ) : null}

  {/* Rating Row */}
  {/* {supplier.rating ? ( */}
   <View style={styles.ratingRow}>
  <View style={styles.ratingBadge}>
    <FontAwesome name="star" size={14} color="#43A047" />
    <Text style={styles.ratingText}> {supplier.rating ?? 4.5} ({supplier.reviews ?? 6})</Text>
  </View>

  
</View>
      {/* <Text style={styles.reviewCount}> ({supplier.reviews})</Text>
      {supplier.credit && (
        <View style={styles.creditBadge}>
        <MaterialCommunityIcons name="credit-card-outline" size={12} color="#047857" />
          <Text style={styles.creditText}>Credit</Text>
        </View>
      )} */}
    {/* </View> */}
  {/* ) : null} */}
</View>

      {/* Action Button */}
      <TouchableOpacity
  onPress={handlePress}
  style={[
    styles.connectButtonWrapper,
    {
      borderColor:
        connectionStatus === 'PENDING' ? '#D1D5DB' : '#2E7D32',
    },
  ]}
>
  <Animated.View
    style={[
      styles.connectButton,
      { transform: [{ scale: connectScale }], backgroundColor: interpolatedConnectBg },
    ]}
  >
    <Text style={styles.connectButtonText}>
      {connectionStatus === 'PENDING'
        ? 'Cancel'
        : connectionStatus === 'RECEIVED_PENDING'
        ? 'Accept'
        : connectionStatus === 'ACCEPTED'
        ? 'Order'
        : connectionStatus === 'UNKNOWN' ? 'Check status' : 'Connect'}
    </Text>

    {connectionStatus === 'PENDING' ? (
      <AntDesign name="close" size={14} color="#72797D" />
    ) : connectionStatus === 'RECEIVED_PENDING' ? (
      <AntDesign name="check" size={14} color="#2E7D32" />
    ) : connectionStatus === 'ACCEPTED' ? (
      <AntDesign name="arrow-right" size={18} color="#2E7D32" />    ) : (
      <MaterialCommunityIcons name="account-plus" size={18} color="#2E7D32" />
    )}
  </Animated.View>
</TouchableOpacity>
    </View>
  );
};

const styles = StyleSheet.create({
  card: {
    backgroundColor: 'white',
    borderRadius: 8,
    borderWidth: 0.2,
    borderColor: '#92999e6b',
    padding: 12,
    marginBottom: 15,
    flexDirection: 'row',
    alignItems: 'center',
      height: 'auto',
  width: '100%',
    // shadowColor: '#000',
    // shadowOffset: { width: 0, height: 2 },
    // shadowOpacity: 0.06,
    // shadowRadius: 6,
    elevation: 3,
  },
  favoriteButton: {
    position: 'absolute',
    top: 6,
    right: 6,
    padding: 2,
    zIndex: 100,
  },

  avatarContainer: {
    flexShrink: 0,
    marginRight: 10,
    width: 72,
    height: 60,
    alignItems: 'center',
    justifyContent: 'center', // Vertical center
  },
  avatar: {
    width: 60,
    height: 60,
    borderRadius: 32,
    resizeMode: 'cover',
    alignSelf: 'center',

  },

  infoContainer: {
    flex:1,
    // marginRight:8,
    // marginTop:4,
    // marginEnd:4,

    // paddingRight:110,
},

  name: {
    fontSize: 16,
    fontWeight: '700',
    color: '#3F4245',
    marginBottom: 1,
    //paddingRight: 19, // <-- add this to prevent text overflow
  },
  description: {
    fontSize: 12,
    color: '#3F4245',
    marginBottom: 1,
  },
  location: {
    fontSize: 10,
    color: '#72797D',
    marginTop: 1,
    marginBottom: 4,
    flexShrink: 1,
  },
  ratingText: {
    fontSize: 10,
    fontWeight: '600',
    color: '#43A047',
  },
  ratingRow: {
  flexDirection: 'row',
  alignItems: 'center',
  marginTop: 4,
},
  reviewCount: {
    fontSize: 10,
    fontWeight: '600',
    color: '#43A047',
  },
  ratingBadge: {
  flexDirection: 'row',
  alignItems: 'center',
  alignSelf: 'flex-start',   // ✅ pill only wraps its own content, doesn't stretch
  backgroundColor: '#E6F4EA',
  borderRadius: 6,
  paddingHorizontal: 8,
  paddingVertical: 3,
},

  creditBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: '#D1FAE5',
    borderRadius: 8,
    paddingHorizontal: 6,
    paddingVertical: 2,
    marginLeft: 8,
  },
  creditText: {
    fontSize: 10,
    color: '#047857',
    fontWeight: '600',
    marginLeft: 3,
  },
  connectButtonWrapper: {
    position: 'absolute',
    bottom: 12,
    right: 12,
  },
  connectButton: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal:9,
    paddingVertical: 6,
    borderRadius: 6,
    borderWidth: 0.2,
    borderColor: '#2E7D32',
    columnGap:4 ,
    // shadowColor: '#000',
    // shadowOffset: { width: 0, height: 1 },
    // shadowOpacity: 0.08,
    // shadowRadius: 3,
    elevation: 2,
  },
  connectButtonText: {
    fontSize: 12,
    fontWeight: '600',
    color: '#2E7D32',
  },
  cancelButton: {
    position: 'absolute',
    bottom: 12,
    right: 12,
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 6,
    borderWidth: 0.2,
    borderColor: '#72797D',
    backgroundColor: 'white',
    columnGap: 6,
  },
  cancelButtonText: {
    fontSize: 12,
    fontWeight: '600',
    color: '#72797D',
  },
});

export default NewSupplierCard;