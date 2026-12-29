import json,os,random,time,threading
from http.server import *
B={'1226':(51.724,51.727,263830,2157467),'0127':(52.955,52.957,179494,2126133),'0227':(54.126,54.14,50406,189240),'0327':(55.571,55.59,37719,252050),'0427':(56.851,56.875,1128,46761),'0527':(58.205,58.495,20,35121),'0627':(0,0,0,30100),'0727':(60.9,60.977,13,17223),'0827':(62.335,62.454,1,3886),'0927':(63.95,64.287,10,8273),'1027':(65.56,65.698,1,2168),'1127':(67.155,67.257,2,1515),'1227':(68.785,68.801,666,14042)}
import datetime
calls=[];Q={k:v[2] for k,v in B.items()}
D=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=3))).strftime('%Y-%m-%d')
def tool(n,a):
    j=lambda:random.choice([0,0,0,.001,-.001,.002])
    if n=='marketSnapshot':
        o=[]
        for s in a['symbols']:
            if s=='USDTRY': b=51.6655+j()+(1 if os.path.exists('/tmp/t/yukselt') else 0);o.append(dict(symbol=s,price=b,bid=b,ask=b+.01,volume=0,quantity=9));continue
            b,k,q,oi=B[s[-4:]]
            if q>100 and random.random()<.5: Q[s[-4:]]+=random.randint(1,40)
            q=Q[s[-4:]];x=j() if b else 0
            o.append(dict(symbol=s,price=(b or 59.561)+x,change=-.034,changePercent=-.07,bid=b+x if b else 0,ask=k+x if k else 0,volume=q*b*1000,quantity=q,priceMean=b,high=b+.02,low=b-.004,ceiling=round(b*1.1,3),floor=round(b*.9,3),preSettlement=b+.03,initialMargin=5689.75))
        return dict(isLive='Anlık',data=o)
    if n=='derivativeAnalysis':
        return dict(rankings=[dict(symbol='F_USDTRY'+k,bid=v[0],ask=v[1],volume=v[2]*v[0]*1000,quantity=v[2],openInterest=v[3]+(random.randint(-3000,5000) if v[3]>40000 else -12 if v[3]<9000 else 0)) for k,v in B.items() if a['period']=='weekly' or v[2]])
    if n=='marketDepth':
        b,k,q,oi=B[a['symbol'][-4:]]
        r=random.Random(int(time.time()/2))
        L=lambda p,s:[dict(price=round(p+s*i*.001*(1 if i<4 else 2),3),quantity=r.choice([1,5,20,107,250,1000,2500]),orderCount=r.randint(1,9)) for i in range(25)]
        return dict(depth=dict(bids=L(b,-1),asks=L(k,1),summary=dict(totalBidQuantity=56025,totalAskQuantity=74990,totalBidWAvg=b-.09,totalAskWAvg=k+.12)))
    if n=='historicalData':
        k=a['symbol'][-4:]
        if a['symbol']=='USDTRY':
            v=51.65;o=[]
            for i in range(200):
                v+=random.uniform(-.0012,.0014);o.append(dict(timestamp=int((time.time()//60*60+6*3600-60*(200-i))*1000),close=round(v,4),quantity=50))
            return dict(allBars=o)
        if a.get('interval')=='1min': return dict(allBars=[dict(timestamp=int((time.time()//60*60+6*3600-60*(60-i))*1000),close=round(B[k][0]+random.choice([-.001,0,.001]),3),quantity=random.choice([3,22,75,124,900])) for i in range(60)])
        if B[k][2]>5000: return dict(tickData=dict(count=2488,trades=[{}]*100))
        T=[('10:57:40',56.85,1,'TBY','TBY'),('11:00:46',56.851,9,'MSA','AKM'),('13:01:59',56.881,1,'VKY','PHC'),('15:42:00',56.857,200,'ACA','COL'),('16:54:45',56.858,16,'MLB','GDK'),('17:09:22',56.891,11,'MLB','TBY'),('17:23:10',56.861,44,'MLB','AKB'),('17:55:21',56.853,31,'MLB','YKR'),('18:01:32',56.88,40,'YKR','YKR'),('18:07:54',56.879,25,'MLB','ACA'),('18:09:42',56.875,10,'MLB','MSA')]
        return dict(tickData=dict(count=len(T),trades=[dict(dateTime=f"{a['startDate']}T{t}.000+0300",price=p,quantity=q,buyer=x,seller=y) for t,p,q,x,y in T]))
class H(BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(s,*a):pass
    def do_POST(s):
        m=json.loads(s.rfile.read(int(s.headers['Content-Length'])));code=200;b=b''
        if s.headers['X-API-Key']!='sk_live_test': code=401
        elif m['method']=='tools/call' and os.path.exists('/tmp/t/sinir'):
            b=json.dumps(dict(jsonrpc='2.0',id=m['id'],result=dict(isError=True,content=[dict(type='text',text='RATE_LIMIT_EXCEEDED: Too many requests. Limit is 60/minute. Retry in 60 seconds. (retryAfterSeconds=60)')]))).encode()
        elif m['method']=='tools/call':
            calls.append((time.time(),m['params']['name'],m['params']['arguments'].get('symbol','')));open('/tmp/t/calls','w').write('\n'.join(map(str,calls)))
            b=json.dumps(dict(jsonrpc='2.0',id=m['id'],result=dict(content=[dict(type='text',text=json.dumps(tool(m['params']['name'],m['params']['arguments'])))]))).encode()
        elif 'id' in m: b=json.dumps(dict(jsonrpc='2.0',id=m['id'],result={})).encode()
        s.send_response(code);s.send_header('Content-Type','application/json');s.send_header('Content-Length',str(len(b)));s.end_headers();s.wfile.write(b)
ThreadingHTTPServer(('127.0.0.1',9912),H).serve_forever()
