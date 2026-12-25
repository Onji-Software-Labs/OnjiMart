import React, {useEffect, useRef, useState} from "react";
import {Text, TouchableOpacity, View} from "react-native";
import {SafeAreaView} from "react-native-safe-area-context";
import {useLocalSearchParams, useRouter} from "expo-router";
import {secureStorage} from "@/lib/secureStorage";
import {decideCredit, getCreditRequest, type CreditRequest} from "@/lib/api/credit";

export default function CreditDetailsScreen() {
  const {creditId} = useLocalSearchParams<{creditId:string}>();
  const router = useRouter();
  const [request,setRequest] = useState<CreditRequest|null>(null);
  const [error,setError] = useState("");
  const [busy,setBusy] = useState(false);
  const lock = useRef(false);
  useEffect(()=>{
    let mounted = true;
    if (!creditId) {setError("No credit request selected.");return;}
    secureStorage.getItem("userId").then(supplierId=>{
      if(!supplierId) throw new Error("Sign in first.");
      return getCreditRequest(supplierId,creditId);
    }).then(data=>{if(mounted)setRequest(data);}).catch(()=>{if(mounted)setError("Could not open this request.");});
    return ()=>{mounted=false;};
  },[creditId]);
  async function resolve(decision:"accept"|"decline") {
    if(!request || lock.current) return;
    lock.current=true;
    setBusy(true);
    setError("");
    try {setRequest(await decideCredit(request.supplierId,request.id,decision));}
    catch(error:any){setError(error?.response?.data?.error || "Could not save the decision.");}
    finally{lock.current=false;setBusy(false);}
  }
  return <SafeAreaView style={{flex:1,backgroundColor:"#fff",padding:20}}>
    <TouchableOpacity accessibilityRole="button" onPress={()=>router.back()}><Text>Back</Text></TouchableOpacity>
    <Text style={{fontSize:22,fontWeight:"700",marginVertical:12}}>Credit request</Text>
    {!!error && <Text accessibilityRole="alert">{error}</Text>}
    {!request && !error && <Text>Loading…</Text>}
    {request && <View style={{gap:12}}>
      <Text>{request.retailerName || "Retailer"}</Text>
      <Text>{request.status === "NEW" ? "Awaiting decision" : request.status === "ONGOING" ? "Approved" : "Declined"}</Text>
      {request.status === "NEW" && <>
        <TouchableOpacity accessibilityRole="button" disabled={busy} onPress={()=>resolve("accept")} style={{padding:12,backgroundColor:"#daf1dd"}}><Text>Approve request</Text></TouchableOpacity>
        <TouchableOpacity accessibilityRole="button" disabled={busy} onPress={()=>resolve("decline")} style={{padding:12,backgroundColor:"#f7e3e2"}}><Text>Decline request</Text></TouchableOpacity>
      </>}
    </View>}
  </SafeAreaView>;
}
