import WorkspaceLaunchpad from '@/components/ui/WorkspaceLaunchpad';
import { OnjiTheme as theme } from '@/constants/OnjiTheme';
// Home tab
import {
  View, Text, StyleSheet, TouchableOpacity,
  ScrollView, TextInput,
  Platform,
  Alert,
  Modal,
  ActivityIndicator,
} from "react-native";
import { useRouter } from "expo-router";
import { Ionicons } from "@expo/vector-icons";
import { useState, useCallback, useEffect, useRef } from "react";
import { useFocusEffect } from "expo-router";
import { secureStorage } from '@/lib/secureStorage';
import axiosInstance from '@/lib/api/axiosConfig';
import { Shop } from '@/constants/StorageKeys'; // adjust path to your project structure
import { SafeAreaView } from 'react-native-safe-area-context';
import {
  createSearchHistory,
  getSearchHistory,
  getSuggestions,
  type CreateSearchPayload,
  type SearchHistoryItem,
  type SuggestionItem,
} from '@/lib/api/retailerSearch';

const isSearchPayloadValid = (
  payload: CreateSearchPayload,
): boolean =>
  Boolean(
    payload.retailerId.trim() &&
      payload.searchText.trim() &&
      payload.searchedId.trim() &&
      (payload.type === 'PRODUCT' || payload.type === 'SUPPLIER'),
  );

export default function RetailerHomeScreen() {
  const router = useRouter();
  
  const isWeb = Platform.OS === 'web';

  const [notificationCount, setNotificationCount] = useState(0);
  const [searchText, setSearchText] = useState('');
  const [searchHistory, setSearchHistory] = useState<SearchHistoryItem[]>([]);
  const [suggestions, setSuggestions] = useState<SuggestionItem[]>([]);
  const [isSearchFocused, setIsSearchFocused] = useState(false);
  const latestSuggestionRequest = useRef(0);
  const latestHistoryRequest = useRef(0);
// Add near your other state
const [shops, setShops] = useState<Shop[]>([]);
// State — note selectedShop holds a full Shop object, not just a string
const [isShopModalVisible, setIsShopModalVisible] = useState(false);
const [selectedShop, setSelectedShop] = useState<Shop | null>(shops[0] ?? null);

// Derive the shop being displayed
const currentShop = selectedShop ?? shops[0];
useEffect(() => {
  const loadShops = async () => {
    const storedShops = await secureStorage.getItem('shopsList');
    const storedShopId = await secureStorage.getItem('shopId');
    if (storedShops) {
      const parsedShops: Shop[] = JSON.parse(storedShops);
      setShops(parsedShops);
      const current = parsedShops.find((s) => s.id === storedShopId) || parsedShops[0];
      setSelectedShop(current);
    }
  };
  loadShops();
}, []);

const handleSelectShop = async (shop: Shop) => {
  setSelectedShop(shop);
  await secureStorage.setItem('shopId', shop.id);
  setIsShopModalVisible(false);
  // Optionally trigger a refetch of dashboard data tied to shopId here
};
  useFocusEffect(
    useCallback(() => {
      const fetchNotificationCount = async () => {
        try {
          const retailerId = await secureStorage.getItem("userId");
          if (!retailerId) return;

          const response = await axiosInstance.get(
            `/api/connections/retailer/${retailerId}/requests`
          );

          setNotificationCount(response.data ? response.data.length : 0);
        } catch (error) {
          console.error("Error fetching notification count:", error);
        }
      };

      fetchNotificationCount();
    }, [])
  );

  const loadSearchHistory = useCallback(async () => {
    const requestId = ++latestHistoryRequest.current;

    try {
      const retailerId = await secureStorage.getItem('userId');
      if (!retailerId) {
        setSearchHistory([]);
        return;
      }

      const history = await getSearchHistory(retailerId);
      if (requestId === latestHistoryRequest.current) {
        setSearchHistory(history);
      }
    } catch (error: any) {
      if (requestId !== latestHistoryRequest.current) return;

      if (error?.response?.status === 404) {
        setSearchHistory([]);
        return;
      }

      console.warn('Unable to load search history:', error?.message ?? error);
    }
  }, []);

  useEffect(() => {
    const keyword = searchText.trim();
    if (!keyword) {
      latestSuggestionRequest.current += 1;
      setSuggestions([]);
      if (isSearchFocused) loadSearchHistory();
      return;
    }

    if (!isSearchFocused) {
      setSuggestions([]);
      return;
    }

    const timeout = setTimeout(async () => {
      const requestId = ++latestSuggestionRequest.current;

      try {
        const results = await getSuggestions(keyword);
        if (
          requestId === latestSuggestionRequest.current &&
          searchText.trim() === keyword
        ) {
          setSuggestions(results);
        }
      } catch (error: any) {
        if (requestId === latestSuggestionRequest.current) {
          setSuggestions([]);
          console.warn('Unable to load search suggestions:', error?.message ?? error);
        }
      }
    }, 350);

    return () => clearTimeout(timeout);
  }, [searchText, isSearchFocused, loadSearchHistory]);

  const handleSearchFocus = () => {
    setIsSearchFocused(true);
    if (!searchText.trim()) loadSearchHistory();
  };

  const handleSearchSelection = async (
    item: SuggestionItem | SearchHistoryItem,
    source: 'suggestion' | 'history',
  ) => {
    const retailerId = await secureStorage.getItem('userId');
    const searchTextForPayload =
      source === 'suggestion'
        ? (item as SuggestionItem).name
        : (item as SearchHistoryItem).searchText;
    const searchedIdForPayload =
      source === 'suggestion'
        ? (item as SuggestionItem).id
        : (item as SearchHistoryItem).searchedId;
    const payload: CreateSearchPayload = {
      retailerId: retailerId ?? '',
      searchText: searchTextForPayload,
      searchedId: searchedIdForPayload,
      type: item.type,
    };

    if (!isSearchPayloadValid(payload)) {
      console.warn('Ignoring invalid retailer search payload');
      return;
    }

    try {
      // Results are shown only after the search has been recorded successfully.
      await createSearchHistory(payload);
      setSearchText(payload.searchText);
      setSuggestions([]);
      setIsSearchFocused(false);
      router.push({
        pathname: '/(retailer)/searchResults',
        params: {
          searchText: payload.searchText,
          searchedId: payload.searchedId,
          type: payload.type,
        },
      });
    } catch (error: any) {
      console.warn('Unable to save search history:', error?.message ?? error);
      Alert.alert('Search unavailable', 'Please try again.');
    }
  };

  const handleSearchSubmit = async () => {
    const keyword = searchText.trim();
    if (!keyword) return;

    try {
      const currentSuggestions = await getSuggestions(keyword);
      const matchingSuggestion = currentSuggestions.find(
        (item) => item.name.trim().toLocaleLowerCase() === keyword.toLocaleLowerCase(),
      );

      if (!matchingSuggestion) {
        setSuggestions(currentSuggestions);
        setIsSearchFocused(true);
        Alert.alert('Choose a suggestion', 'Select a product or supplier from the matching results.');
        return;
      }

      await handleSearchSelection(matchingSuggestion, 'suggestion');
    } catch (error: any) {
      console.warn('Unable to load search suggestions:', error?.message ?? error);
      Alert.alert('Search unavailable', 'Please try again.');
    }
  };

  const horizontalPadding = 16;

  return (
    <View style={styles.container}>
    <SafeAreaView style={{ flex: 1, backgroundColor: theme.paper }} edges={['top']}>
    
      <ScrollView 
        showsVerticalScrollIndicator={false}
        contentContainerStyle={{ paddingBottom: 27 }}
      >

 {/* HEADER */}
<View
  style={{
    paddingHorizontal: horizontalPadding,
    paddingTop: 10,
    paddingBottom: 8,
    backgroundColor: '#FFFFFF',
    zIndex: 10,
    position: 'relative',
  }}>

  {/* Shop & Icons */}
  <View style={{ flexDirection: 'row', alignItems: 'flex-start', justifyContent: 'space-between', zIndex: 2 }}>
<View style={{ flex: 1 }}>
  <Text style={{fontSize: 11, fontWeight: '800', letterSpacing: 1, color: theme.secondaryText}}>
    DELIVER TO
  </Text>

  <TouchableOpacity
    onPress={() => shops.length > 0 && setIsShopModalVisible(!isShopModalVisible)}
    disabled={shops.length === 0}
    style={{
      flexDirection: 'row',
      alignItems: 'center',
      marginBottom: 4
    }}>
    <Text style={{
      fontSize: 19,
      flexShrink: 1,
      fontWeight: '700',
      color: '#1F2937',
      marginRight: 9
    }}>
      {shops.length === 0 ? 'No shop selected' : (currentShop?.name ?? 'Select a shop')}
    </Text>
    {shops.length > 0 && (
      <Ionicons
        name={isShopModalVisible ? "chevron-up" : "chevron-down"}
        size={20}
        color="#6B7280"
      />
    )}
  </TouchableOpacity>

  {shops.length > 0 && (
    <Text style={{
      fontSize: isWeb ? 14 : 13,
      color: '#6B7280',
      marginBottom: 2
    }}>
      {[currentShop?.city, currentShop?.location, currentShop?.pincode]
        .filter(Boolean)
        .join(', ')}
    </Text>
  )}

  {/* Shop Dropdown */}
  {isShopModalVisible && shops.length > 0 && (
    <View style={{
      position: 'absolute',
      top: 60,
      left: 0,
      right: 0,
      backgroundColor: '#FFFFFF',
      borderRadius: 12,
      borderWidth: 1,
      borderColor: '#E5E7EB',
      shadowColor: '#000',
      shadowOffset: { width: 0, height: 4 },
      shadowOpacity: 0.1,
      shadowRadius: 8,
      elevation: 8,
      zIndex: 20
    }}>
      {shops.map((shop, index) => (
        <TouchableOpacity
          key={index}
          onPress={() => {
            setSelectedShop(shop);
            setIsShopModalVisible(false);
            handleSelectShop(shop);
          }}
          style={{
            padding: 16,
            borderBottomWidth: index < shops.length - 1 ? 1 : 0,
            borderBottomColor: '#F3F4F6'
          }}>
          <Text style={{
            fontSize: 16,
            fontWeight: shop.name === currentShop?.name ? '600' : '400',
            color: shop.name === currentShop?.name ? '#059669' : '#1F2937'
          }}>
            {shop.name}
          </Text>
          <Text style={{
            fontSize: isWeb ? 14 : 13,
            color: '#6B7280',
            marginTop: 4
          }}>
            {[shop?.city, shop?.location, shop?.pincode].filter(Boolean).join(', ')}
          </Text>
        </TouchableOpacity>
      ))}
    </View>
  )}
</View>

    {/* Icons */}
    <View style={{ flexDirection: 'row', marginLeft: 12, zIndex: 20, elevation: 10 }}>
      <TouchableOpacity
        accessibilityRole="button"
        accessibilityLabel="Notifications"
        onPress={() => router.push('/(retailer)/notifications' as any)}
        style={{
          width: 44,
          height: 44,
          borderRadius: isWeb ? 22 : 20,
          backgroundColor: notificationCount > 0 ? '#E8F5E9' : '#F3F4F6',
          borderWidth: 1.5,
          borderColor: notificationCount > 0 ? '#2E7D32' : '#D1D5DB',
          alignItems: 'center',
          justifyContent: 'center',
          marginRight: 8,
        }}>
        <Ionicons name="notifications-outline" size={isWeb ? 24 : 20} color={notificationCount > 0 ? '#2E7D32' : '#9CA3AF'} />
        {notificationCount > 0 && (
          <View style={{
            position: 'absolute',
            top: -4,
            right: -4,
            minWidth: 18,
            height: 18,
            borderRadius: 9,
            backgroundColor: '#2E7D32',
            borderWidth: 1.5,
            borderColor: '#FFFFFF',
            alignItems: 'center',
            justifyContent: 'center',
            paddingHorizontal: 4,
          }}>
            <Text style={{ color: '#FFFFFF', fontSize: 10, fontWeight: '700' }}>{notificationCount}</Text>
          </View>
        )}
      </TouchableOpacity>

      <TouchableOpacity
        onPress={() => router.push('/(retailer)/profile' as any)}
        style={{
          width: 44,
          height: 44,
          borderRadius: isWeb ? 22 : 20,
          backgroundColor: '#E8F5E9',
          borderWidth: 1.5,
          borderColor: '#2E7D32',
          alignItems: 'center',
          justifyContent: 'center'
        }}>
        <Ionicons name="person-outline" size={isWeb ? 24 : 20} color="#2E7D32" />
      </TouchableOpacity>
    </View>
  </View>
</View>

        {/* Search */}
        <View style={styles.searchBarWrapper}>
          <View style={styles.searchBar}>
            <Ionicons name="search-outline" size={18} color="#999" />
            <TextInput
              placeholder="Search products or suppliers"
              accessibilityLabel="Search products or suppliers"
              placeholderTextColor={theme.secondaryText}
              style={styles.searchInput}
              value={searchText}
              onChangeText={setSearchText}
              onFocus={handleSearchFocus}
              onSubmitEditing={handleSearchSubmit}
              returnKeyType="search"
            />
            <TouchableOpacity
              accessibilityLabel="Search"
              onPress={handleSearchSubmit}
              hitSlop={8}
            >
              <Ionicons name="arrow-forward-circle" size={22} color="#2E7D32" />
            </TouchableOpacity>
          </View>
          {isSearchFocused && !searchText.trim() && searchHistory.length > 0 && (
            <View style={styles.searchHistorySection}>
              <Text style={styles.searchSectionLabel}>Recent searches</Text>
              <View style={styles.searchChipRow}>
                {searchHistory.map((item) => (
                  <TouchableOpacity
                    key={item.id}
                    style={styles.searchChip}
                    onPress={() => handleSearchSelection(item, 'history')}
                  >
                    <Ionicons name="time-outline" size={14} color="#2E7D32" />
                    <Text style={styles.searchChipText} numberOfLines={1}>
                      {item.searchText}
                    </Text>
                  </TouchableOpacity>
                ))}
              </View>
            </View>
          )}
          {isSearchFocused && searchText.trim().length > 0 && suggestions.length > 0 && (
            <View style={styles.suggestionList}>
              {suggestions.map((item) => (
                <TouchableOpacity
                  key={`${item.type}-${item.id}`}
                  style={styles.suggestionItem}
                  onPress={() => handleSearchSelection(item, 'suggestion')}
                >
                  <Ionicons
                    name={item.type === 'PRODUCT' ? 'cube-outline' : 'storefront-outline'}
                    size={18}
                    color="#2E7D32"
                  />
                  <View style={styles.suggestionTextWrapper}>
                    <Text style={styles.suggestionName}>{item.name}</Text>
                    <Text style={styles.suggestionType}>
                      {item.type === 'PRODUCT' ? 'Product' : 'Supplier'}
                    </Text>
                  </View>
                </TouchableOpacity>
              ))}
            </View>
          )}
        </View>

        <WorkspaceLaunchpad
          role="retailer"
          primary={{title:'Find suppliers',detail:'Find partners to order from and restock your store.',icon:'people-outline',onPress:()=>router.push('/(retailer)/(tabs)/supplier')}}
          actions={[
            {title:'Open cart',detail:'Review items and check out.',icon:'bag-handle-outline',onPress:()=>router.push('/(retailer)/(tabs)/cart')},
            {title:'Invoices & credit',detail:'Review invoices and credit requests.',icon:'receipt-outline',onPress:()=>router.push('/(retailer)/(tabs)/invoice')},
          ]}
        />

      </ScrollView>
      </SafeAreaView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#F5F5F5" },

  /* Header */
  headerWrapper: { backgroundColor: "#FFFFFF", position: "relative", overflow: "hidden", paddingBottom: 16 },
  topIllustration: { position: "absolute", right: 60, bottom: 0, width: 180, height: 130 },
  headerContent: { flexDirection: "row", justifyContent: "space-between", alignItems: "center", paddingHorizontal: 16, paddingTop: 8, paddingBottom: 4 },
  storeBadge: { backgroundColor: "#fff", borderRadius: 20, paddingHorizontal: 10, paddingVertical: 3, alignSelf: "flex-start", marginBottom: 3, borderWidth: 1, borderColor: "#C8E6C9" },
  storeBadgeText: { fontSize: 11, color: "#555", fontWeight: "500" },
  storeNameRow: { flexDirection: "row", alignItems: "center", gap: 4 },
  storeName: { fontSize: 20, fontWeight: "700", color: "#1A1A1A" },
  storeAddress: { fontSize: 12, color: "#555", marginTop: 1 },
  headerRight: { flexDirection: "row", alignItems: "center", gap: 10 },
  greenCircleButton: { width: 44, height: 44, borderRadius: 22, backgroundColor: "#C8E6C9", justifyContent: "center", alignItems: "center", position: "relative" },

  /* Search */
  searchBarWrapper: { backgroundColor: "#fff", paddingHorizontal: 16, paddingVertical: 5 },
  searchBar: { flexDirection: "row", alignItems: "center", backgroundColor: theme.paper, borderWidth: 1, borderColor: theme.line, minHeight: 48, borderRadius: 14, paddingHorizontal: 12, paddingVertical: 7, gap: 10 },
  searchInput: { flex: 1, fontSize: 14, color: "#333" },
  searchHistorySection: { marginTop: 12 },
  searchSectionLabel: { fontSize: 12, fontWeight: '600', color: '#6B7280', marginBottom: 8 },
  searchChipRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  searchChip: { flexDirection: 'row', alignItems: 'center', gap: 5, maxWidth: '100%', backgroundColor: '#E8F5E9', borderWidth: 1, borderColor: '#A5D6A7', borderRadius: 18, paddingHorizontal: 10, paddingVertical: 7 },
  searchChipText: { color: '#2E7D32', fontSize: 13, fontWeight: '500', maxWidth: 180 },
  suggestionList: { backgroundColor: '#FFFFFF', borderRadius: 12, borderColor: '#E5E7EB', borderWidth: 1, marginTop: 8, overflow: 'hidden' },
  suggestionItem: { flexDirection: 'row', alignItems: 'center', gap: 10, paddingHorizontal: 12, paddingVertical: 12, borderBottomColor: '#F3F4F6', borderBottomWidth: 1 },
  suggestionTextWrapper: { flex: 1 },
  suggestionName: { color: '#1F2937', fontSize: 14, fontWeight: '500' },
  suggestionType: { color: '#6B7280', fontSize: 12, marginTop: 2 },
});
