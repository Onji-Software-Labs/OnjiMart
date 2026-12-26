import React from 'react';
import { Image, Pressable, StyleSheet, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { OnjiTheme as t } from '@/constants/OnjiTheme';

type Name = React.ComponentProps<typeof Ionicons>['name'];
type Action = { title: string; detail: string; icon: Name; onPress: () => void };
type Props = { role: 'retailer'|'supplier'; primary: Action; actions: readonly Action[] };

export default function WorkspaceLaunchpad({role,primary,actions}: Props) {
  const retail=role==='retailer';
  return <View style={s.root}>
    <View style={s.hero}>
      <Image source={retail ? require('../../assets/images/farms.jpg') : require('../../assets/images/fresh.jpg')} accessibilityIgnoresInvertColors accessible={false} resizeMode="cover" style={s.image}/>
      <View style={s.heroCopy}>
        <Text style={s.eyebrow}>{retail?'RETAILER WORKSPACE':'SUPPLIER WORKSPACE'}</Text>
        <Text accessibilityRole="header" style={s.title}>{retail?'Restock your shop.':'Run today’s orders.'}</Text>
        <Text style={s.description}>{primary.detail}</Text>
      </View>
      <Pressable accessibilityRole="button" accessibilityLabel={primary.title} onPress={primary.onPress} style={({pressed})=>[s.primary,pressed&&s.pressed]}>
        <Text style={s.primaryLabel}>{primary.title}</Text><Ionicons name="arrow-forward" size={18} color={t.forest}/>
      </Pressable>
    </View>
    <Text accessibilityRole="header" style={s.section}>Quick actions</Text>
    <View style={s.group}>
      {actions.map((a,i)=><Pressable key={a.title} accessibilityRole="button" accessibilityLabel={a.title} accessibilityHint={a.detail} onPress={a.onPress} style={({pressed})=>[s.row,i>0&&s.line,pressed&&s.rowPressed]}>
        <View style={s.icon}><Ionicons name={a.icon} size={21} color={t.forest}/></View>
        <View style={s.rowCopy}><Text style={s.rowTitle}>{a.title}</Text><Text style={s.rowDetail}>{a.detail}</Text></View>
        <Ionicons name="chevron-forward" size={17} color={t.secondaryText}/>
      </Pressable>)}
    </View>
  </View>
}
const s=StyleSheet.create({
  root:{paddingHorizontal:16,paddingTop:12,gap:12},
  hero:{borderRadius:22,overflow:'hidden',padding:17,backgroundColor:t.forest,gap:13},
  image:{position:'absolute',right:0,top:0,bottom:0,width:'52%',height:'100%',opacity:0.17},
  heroCopy:{maxWidth:440,gap:5},
  eyebrow:{fontSize:11,lineHeight:16,letterSpacing:1.1,fontWeight:'800',color:t.lime},
  title:{fontSize:28,lineHeight:33,fontWeight:'800',letterSpacing:-0.8,color:t.white},
  description:{fontSize:14,lineHeight:20,color:'#E3F0E7'},
  primary:{minHeight:44,alignSelf:'flex-start',maxWidth:'100%',flexDirection:'row',alignItems:'center',gap:8,borderRadius:t.radius.action,paddingHorizontal:12,paddingVertical:8,backgroundColor:t.lime},
  primaryLabel:{color:t.forest,fontSize:14,fontWeight:'800',flexShrink:1},
  pressed:{opacity:.82},
  section:{fontSize:18,fontWeight:'800',color:t.ink,marginTop:3},
  group:{borderWidth:1,borderColor:t.line,borderRadius:t.radius.card,backgroundColor:t.white,overflow:'hidden'},
  row:{flexDirection:'row',gap:10,minHeight:58,paddingVertical:9,paddingHorizontal:12,alignItems:'center'},
  line:{borderTopWidth:1,borderTopColor:t.line},
  rowPressed:{backgroundColor:t.paper},
  icon:{width:34,height:34,borderRadius:10,backgroundColor:t.mint,alignItems:'center',justifyContent:'center'},
  rowCopy:{flex:1,minWidth:0},
  rowTitle:{fontSize:14,fontWeight:'800',color:t.ink},
  rowDetail:{fontSize:12,lineHeight:17,color:t.secondaryText,marginTop:2}
});
