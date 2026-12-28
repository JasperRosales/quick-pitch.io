package io.quickpitch.core

// Word lists for [Ear]. They come from the pronunciations in the CMU dictionary and how common each word is in wordfreq.

/**
 * Words that sound alike to somebody, or something, that doesn't tell v from b, f from p, th from t or d, and z from s,
 * or that misses the t at the end of "fast". A star marks words so common that they need a second look.
 */
internal const val SOUND_ALIKES =
    """
        time* thyme, new* knew* gnu, new* knew*, good* goode, first* purse furs pers, see* sea* sci zee sie tse xie, back* beck baek bec bak, way* weigh wei
        whey, right* write* wright rite, day* dae dey, still* steel steal steele, world* whirl, great* grate, through* true* threw thru, last* less* les lest
        lass, best* vast bass vest bess baz, man* men* meant* mann manned mend, home* holm, look* luke luc, use* used* hughes yous, both* vote* boat, part*
        fart, better* batter, find* fine* pine fined pint fein, high* jai hye, little* lethal, old* ole olde, since* scenes sins, thing* ting, house* housed,
        place* placed plays, school* schooled, next* necks, end* ann anne aunt ant ent ahn nth, found* pound, feel* field* filled fill phil pill peel filth
        peeled fil, team* theme tim, keep* kip, please* pleased pleas fleece fleas flees, put* foot foote, free* pre* prix pri, left* laughed leapt, city*
        citi, days* dazed daze, lot* lat lotte lott, night* knight nite, few* pew phew pugh, real* reel, called* call*, set* sat seth, thought* taught taut,
        done* dunn dun dunne, week* weak wick, full* pull pool pulled fool fooled poole pooled, live* leave* lib liv, point* pointe, read* red* rad, read* rid
        reed reid, told* toll, bad* bed*, four* pour fore por pore, mean* min mint mein minh, once* ones*, tell* tel, seen* scene* sin sinn sinned syn, based*
        base* bass vase bays, white* wight whyte, white* whyte, far* par parr farr, side* sighed syed, though* tho dough doe doh, try* tri, line* lined, says*
        sas zest sass, says* sees cease seized seas ceased seize sis cyst, service* serviced, open* opened, season* seasoned, thank* tank, war* wore wor,
        whole* hold* hole holt holed, car* carr, face* phase faced pace pays paste paced phased faze, per* fur fir fer pur, president* precedent, story*
        storey, course* corps cores coarse, health* held* hell* hal halle, least* list* lease liz leased lis lees, means* mince mints minced, news* nous
        noose, able* abel, friends* france* franz, post* pose posed foes pows, thanks* tanks, young* yung, fact* packed pact, given* gibbon, guys* guise,
        half* hap hep, hand* han hen, level* leveled levelled, mind* mined, single* singled, coming* cumming, control* controlled, death* debt dat, pay* fay
        faye pei fey, lost* loss* laws los, win* wind wynn winn wynne, else* als els, john* jon, air* heir err ere eyre, bit* beat* beet, friend* fran, hit*
        heat heath, nice* knees niece nist, yeah* yeh, york* yorke, class* classed, close* closed* clothes, past* fast* pass* passed* fest pest fez, cause*
        cost* cars caused coz kos, cause* cost* caused cos, due* doo dew deux, question* questioned, series* ceres, wait* weight* waite, ask* esque, north*
        norte, light* lite, low* lowe, million* millionth, morning* mourning, buy* bye bae vie, deal* dill, rather* rudder, reason* recent* risen reasoned,
        turn* turned*, whether* weather, check* czech cheque, heart* hart hearth, asked* ass* est ast assed ess, fun* fund pun punt, living* leaving*, phone*
        phoned, easy* izzy, plan* plant planned, six* sixth seeks sikhs, west* wes, ready* reddy, son* sun*, current* curran, current* kern, experience*
        experienced, heard* herd hurd, meet* meat myth mit mitt, program* programme, chance* chants, father* fodder, process* processed, gave* gabe, month*
        mun, board* bored, main* maine mane mayne, road* rode rhode, seems* sims seams simms, force* forced pores fours pours, price* prize priced fries
        prized pryce, rest* ras, space* spaced, wife* wipe, killed* kill* keel kilt kiel, land* lend lent lan len, miss* missed midst mist mis, sex* sacks
        sachs sax, site* sight cite, eyes* ice* iced ais, june* joon, position* physician positioned, total* totaled totalled, died* dyed, happened* happen*,
        lead* led* lad, lead* lid, share* cher, won* juan wan wand, center* centre*, couple* coupled, dead* dad*, return* returned, rights* writes rites,
        sense* cents sends sands sans sensed sens scents, star* starr, test* tess, view* vue, weeks* wicks, break* brake, higher* hire, sorry* sari, design*
        designed*, gold* goal*, gone* gaunt, guess* gas* guest guessed gassed gaz, king* qing, learn* learned learnt, brought* broth, east* ease eased, hands*
        hence hans hens, press* pressed pres, role* roll rolled, sent* send* san* cent sand sen scent zen sant, bill* built* build* billed beale ville veal
        beal, cool* cooled kool, source* sores soars, lives* leaves, reading* redding, stand* stan stent, tax* text* taxed tex techs, blue* blew bleu, fall*
        paul* fault pol pall, fall* pall, feeling* filling peeling, felt* fell pal pell pelt felled, green* greene grin grinned, model* modeled, size* sized
        sighs, step* staff* steph steppe, trust* thrust truss, forward* foreword, hey* hay, key* qui quay kee, mom* mam, page* paige, paid* fade, review*
        revue, chief* cheap chip, cup* cuff, style* styled, august* aug, oil* oiled, serious* sirius, title* titled, born* borne bourne, damn* dam, met* matt
        math mat meth matte, release* released*, code* coed, council* counsel, hair* hare herr, increase* increased*, lose* loose luiz luce, michael* micheal,
        pick* peak pic peek pique, race* raised raise rays res raced, seem* sim seam, seven* seventh, sign* signed sine zine, daily* daly daley, die* thy dye
        dai, knows* nose nosed, voice* boys* voiced boyce boyz, listen* listened, practice* practiced, practice* practiced practise practised, sir* sur,
        waiting* weighting, ways* waste waist weighs, access* excess accessed, deep* dip diff, mark* marc merc, sleep* slip, table* tabled, ten* tend tent tan
        tenth tenn tanned, ball* vault bald, box* boxed vox, piece* peace* fees feast fist peas fizz pease, straight* strait, wall* walt wal walled, wrote*
        rote, allowed* aloud, fans* pants fence pens pence pans fenced, february* feb, gives* gibbs, pain* paint faint payne paine pane pained fein, response*
        responds, rock* roc, shall* shell shalt shelled, cold* coal cole colt kohl kol, eight* ate eighth, eye* aye, limited* ltd, sales* sails, spent* spend*
        span spanned, track* trek, addition* edition, anti* ante auntie, brown* browne, capital* capitol, double* doubled, plans* plants, pressure* fresher,
        station* stationed, campaign* campaigned, content* contend, cross* crossed krause, focus* focused focussed, focus* focused focussed, join* joined
        joint, kept* capped, miles* myles, region* regent reagent, travel* traveled travelled treble, fair* pair fare pear faire fer, feet* fit* fifth pit
        pete feat pitt peat, kid* kidd keyed, sale* sail sailed salle, welcome* wellcome, sell* cell sal sel, clean* cleaned clint, favorite* favourite, sold*
        soul sole seoul sol, teams* themes, announced* announce, gun* gunn gunned, train* trained, fear* peer pier, goals* golds, letter* latter, bar* barr
        barre, battle* battled bethel, features* pitchers, pro* fro, reach* rich*, rule* ruled, dance* dense danced thence dens dents, defense* depends
        defence defends, none* nun nunn, ship* sheep schiff, worst* worse, band* van ben ban banned bend bent vent benn, beach* beech, cash* cache, fan* pan
        pen penn penned fend pant panned pent penh fen, imagine* imagined, lack* lac, wear* ware, address* addressed, bought* baht, bought* bot, color*
        colour, color* caller, commission* commissioned, finish* finnish, grand* grant grande gran, patients* patience, skin* skinned, supposed* suppose,
        sweet* suite, thus* dust, caught* cot, disease* deceased diseased desist, feels* fields pills fills peels, gay* gaye gai, machine* machined, notice*
        noticed, shown* shone, sit* seat, trip* tripp, carry kerry carrie carey cary kari carrey, explain explained, fully pulley, male mail mailed, mrs
        misses, smith smyth, texas taxes, advice advised advise, block bloc bloch, holy wholly, peter fitter, prices prizes, sick seek sic sikh zeke, theory
        thierry teary, hall halt haul hauled, mass mess messed mast masse massed, nine ninth, produced produce, ran rent rand rant ren wren, app epp, coffee
        copy coffey, condition conditioned, flight plight, google googled, putting footing, queen quinn, sitting seating, channel channeled, distance
        distanced, fat path pet pat, losing loosing, mobile mobil, prior pryor friar fryer, screen screened, serve serb, lie lai, sad zed, wind wine whine,
        brand brent bran brandt brant, bus buzz bust buzzed buss, covered cupboard, fourth port fort forth forte porte, mental mantle mantel, mentioned
        mention mansion, mostly mosley, realize realized realise realised, remain remained, scale scaled, tom thom, click clique, failed fail pale, faith fate
        pate fait, fashion passion fashioned, feature pitcher, hill heal heel healed hilt heeled, jack jacques, louis lewis louise luis, louis louie lui,
        metal methyl, mid mead meade, paris ferris fairies ferries fairest, profile profiled, rose roast rows, basis bases vases, basis bases bassist, chris
        kris crease criss cris, gain gained, rise rice, stone stoned, wild wilde weil, winner wiener, bag beg, bet bath bat vet beth vat, camp kemp, cast
        caste cas cass, christ cries, handle handled handel, till til tilt teal, trouble troubled, cat kat kath, function functioned, influence influenced,
        los lows, mary marry merry, progress progressed, birth bert berth burt vert, dear deer deere, host hose hoes, inc ink, labor labour, tough tuff,
        balance balanced, boss vase bos vos, boss voss, dress dressed, fellow palo fallow, horse whores horst hors, net nat nath, aid aide ade, buying vying,
        cells sells celts, concerned concern, ends ants aunts, file filed pile piled pyle, fix fixed picks peaks, fly ply, frank prank franc franck, surprise
        surprised, bigger vigor, breaking braking, funds puns, henry henri, iron ironed, mad med, martin martyn martine, reference referenced, sites sights
        cites, web webb, bay bey, core corps cor, guard garde, lee leigh lea, lies lice, medicine madison, presence presents, reduce reduced, shoot chute,
        steps staffs, stress stressed, tea tee thi, britain britton briton, facts packs fax pax pacs, flat platt platte, fuel fueled fuelled, harry hairy, ill
        eel, introduced introduce, links lynx, picked peaked, pieces pcs pisses feces, plane plain, prince prints, scott scot, sky skye, valley belly, willing
        wheeling, zone sewn zoned sown, advanced advance, bear bare baer, feelings fillings, mix mixed meeks, promise promised, proposed propose, purchase
        purchased, rain reign rein rained reigned, vice buys, beer veer, command commend, crew crewe, ensure insure, forest forrest porous, profit prophet,
        suit soot, wins winds, behavior behaviour, expensive expansive, homes holmes, honor honour, ray rey rae rea wray, tech tack tac tak tec tek, trees
        threes trieste, combined combine, email emailed, exercise exercised, express expressed, flow flo plough, hero hiro, loan lone loaned, appeal appealed
        afield, device devised devise, era ara, feed peed, grown groan, legs lags, route root ruth, route rout, schedule scheduled, abuse abused, discuss
        discussed, fox pox foxx, holiday holliday, laugh lap, leg lag, max macs mex maxx, pack pac peck pak fac, chain chained, cook cooke, finance financed,
        hits heats, korea correa, leads leeds lids, maintain maintained, revealed reveal rebuild rebuilt, taxes taxis, taylor tailor, acts axe axed,
        determined determine, faster pastor, lay les lei ley, residents residence, smile smiled, talent talon, tony toni, votes boats, bird byrd, bowl bold
        bolt volt bowled, context contacts, dying dyeing, falls false faults, neck nec knack, positions physicians, champion championed, cream creme, jail
        jailed, jim gym, mayor mayer, minor miner, signal signaled signalled, struggle struggled, voting boating, walls waltz, wave waive, draft draught,
        finds fines pines pints, laughing lapping, stands stance, birds berths, bomb bom balm, bomb baum, cycle cycled, don donned, holds holes, painting
        fainting, row roe rowe roh rho, salt saul, wales whales, assistance assistants, bell belt belle val bel bal, bond bon bonn, corporation corp, faces
        phases, faces phases paces, folks pokes, mile mild, nick nic nik, brazil brasil, favor favour faber favre, independence independents, kiss keys kissed
        keyes, load loathe, replace replaced replays, sentence sentenced, teeth tit, bottle bottled, chat chet, detail detailed, index indexed, lane lain,
        scheme skim, shift shipped, weekly weakly, button buttoned, combat kombat, crown crowned, defined define, depending defending, excuse excused, grace
        graze graced grazed grays, laid lathe, pattern patterned, premier premiere, sleeping slipping, circle circled, depth daft deft, earned earn urn,
        manner manor, panel fennel, roads rhodes, tip thief tiff, calm com comm, dumb dum, hide hyde, refused refuse, sing singh, burn burned burnt byrne bern
        verne vern, deaths debts, hat hath, hidden heathen, pounds lbs pounce, raw rah, regions regents reagents, sample sampled, seats sits, sydney sidney,
        tries thrice, balls vaults, bills builds, breath brett brat bret, chest chess chez chaz, joseph josef, license licensed licence, pilot pilate, pink
        fink, principal principle principled, recognize recognized recognised recognise, theatre theater, witness witnessed, aim ame aime, cap calf, dan den
        dent, exposed expose, fed pad fad, fee pee pea, jan gen jen gent jenn, lock locke loch lok, opposed oppose, organized organize, semi sammy sami, tie
        thai thigh tae tai pty, trend trent tran, wealth weld welt, wise weiss, bread brad bred, contain contained, facing pacing phasing, ford poured,
        founded pounded, lift leapt, miller millar, neighborhood neighbourhood, racing raising, sons suns, stephen steven, wheel wheeled wil wilt wield willed
        weil, wheel wheeled, bush busch, davis davies, eric erik erich erick, hunt hon hun, kong cong, marks marx, obtained obtain, pride fried, rough ruff,
        santa sena senna, smell smelled smelt, studied studded, tone toned, grey gray, meal mill mil milled mille, sarah sara zara serra, sharp sharpe, bone
        boned, brian bryan bryant, confused confuse, defend depend, elizabeth elisabeth, extent extend, fishing phishing, gate gait, jews juice, lesson lessen
        lessened, mount mound, nights knights, tears tiers, thin teen tin tint, tied tide tithe, accused accuse, breaks brakes, cats katz, colors colours,
        files piles, founder pounder, hills heels heals, hip heap, hitting heating, shock jacques, silence silenced, thick tick tic teak, tons tonnes, alan
        allen ellen allan, castle kessel, flash flesh, gross grows grossed, jeff geoff jap, mac mack mak mech, minds mines, palace fellas, protest protests,
        refer rougher, refer reaper ripper, rome roam, suffer supper, trail trailed, chase chased chaste, jimmy jimi jimmie, kelly kelley cali, mini minnie,
        muscle muzzle, picking peking peaking peeking, roles rolls, settled settle, thread tread, andy andi, bags begs, charlie charley, label labeled
        labelled, pitch peach fitch, assist aziz, centers centres, flower flour, jane jain jayne, kit keith, lab lev, principles principals, racist races
        raises, skill skilled, soil soiled, suck suk, trash thrash, anthony antony, boost booze boos, colonel kernel, deck dec dak dac, dies dice dyes diced,
        lowest lois, saint sane seine zane, telephone telephoned, trans trends trance, abandoned abandon, bid bead, buried varied, columbia colombia,
        convinced convince, crystal krystal, dean din deen deane, decline declined, desert dessert, hop hof, installed install, landing lending, nah naw,
        nurse nursed, pray prey fray frey, recall recalled, sheet sheath, thrown throne, assigned assign, critics critiques, entrance entrants, fallen pollen,
        francis frances, gary garry, intense intends intents, medal meddle, roger rodger, ross ros, serves serbs, yep yap, adds ads, angle angled, clark
        clarke, grass gras, jay jae, races raises, styles stiles, whilst wilds, anna ana, bands bans benz vans vance bends vents, cop cough, creek crick,
        lands lens lance lends, matthew mathieu mathew, reverse rivers reversed, seed sid cid syd cede, spell spelled, sword soared, tongue tung, wayne waned
        wane, anderson andersen, coat cote, divorce divorced, doc dock, gene jean jin gin jeanne, meets myths meats, melbourne malvern, salary celery, strip
        streep, threatened threaten, breast brass bras, cant ken kent canned cannes kan kant, expand expend, gorgeous gorges, heroes heros, johnny johnnie
        gianni, leather ladder, lips leafs leaps, ought auth, painted fainted, poll pole fold polled foal, pulling fooling pooling, rep wrap rap ref raf, rob
        robb, tear terre, tear tier, ties thighs, wolf wolfe wolff woolf, bruce bruised bruise brews, impressed impress, kate cate, roots routes, tail tale
        tailed, twin tween, billy billie, boots booths, commit cometh, intention intentioned, knee nee nie, priest freeze frees, robin robben, robin robyn,
        russell russel, blast blessed bless, complaint complain complained, del dealt dell dal, eve yves, justin justine, rick ric wreak, versus verses, ali
        ollie olly, bite byte beit, checks cheques czechs, jazz jess jest jas, lawrence laurence, oscar oskar, praise phrase praised prays, ruin ruined, sean
        shawn shaun, sec sack zach sac zack zak cech, triple tripled, bow vow bao, bow beau boe, craft kraft crept, deeper differ defer dipper, enable
        enabled, graham gram graeme, hillary hilary, hurts hertz, petition petitioned, sauce saws, seal sealed zeal sill sil silt, shield gilles, beast bees
        vis bis biz bes, beef beep biff, cited sighted, clay klay, delhi deli, dialogue dialog, disabled disable, lisa liza, loop lupe, mall malt mol maul
        mauled, overseas oversees, relax relaxed, sacrifice sacrificed, ton tonne, breathing breeding, con khan conn kahn conned, dependent defendant, dual
        duel, expanded expended, greece grease greased, gulf gulp, intent intend, judgment judgement, moore moor, moore mor, philip phillip philipp, pin finn
        fin pinned fiend, thompson thomson, auction auctioned, composed compose, dawn dawned, fits pits fitz feats pitts, maryland marilyn, murray marie,
        traveling travelling, tune tuned toon, vessel basil vassal, alice ellis alleys, barry vary berry bury barrie barre, borders boarders, breathe breed,
        clip cliff, jerry gerry, offense offends, refugees refuges, rip reef reap riff, ted tad thad, waited weighted, warren warrant, worn warned warn, yea
        yay, adams addams, aids aides, alpha alfa, danny denny, des das, des thee dee dea, gains gaines, inquiry enquiry, lion lyon, pipe fife, reads reeds
        wreaths, roy roi, stewart stuart, tracking trekking, wells welles, wheels wills wields, burns byrnes, carl karl, dirt dearth, diverse divers, lazy
        lacey lacy, mama momma mamma, marshall martial marshal, mitchell michel, naval navel, neighbors neighbours, shoe zhou shu zhu hsu shoo, terry terri
        teri, aaron errand aron errant, burden burdened, chef shep, complaints complains, discipline disciplined, expense expands expanse, greg gregg,
        margaret marguerite, serial cereal, shed shad, bearing baring bering, beats bits beets, bin bean vin bein bien, bobby bobbi bobbie, cancelled cancel
        canceled, cheaper chipper, cruise cruz crews cruised, folk poke polk, leaf lip leap, mills meals, perry fairy ferry parry, sue zoo soo sioux, theories
        theorist, winds wines, aims ames, arc ark, beaten bitten, bitter beater, chips chiefs, disability disabilities, douglas douglass, duck duc, males
        mails, meters metres, nail nailed, sink sync zinc, souls soles, swiss suisse, amy aimee, barbara barbra, dismissed dismiss, dose dos, laser lazar,
        patch fetch, punk funk, stepped staffed, vessels vassals, boot booth, bucks bucs, coin coined, colored coloured, humor humour, insight incite, lit
        leith, mar maher marr, pie phi fae, ram rem, sustained sustain, trace traced trays, accepting excepting, basement baseman, bias biased, ceiling
        sealing, chill chilled, collapse collapsed, contents contends, earl earle, grain grained, grid greed, lions lyons, liver lever, patent patton patten,
        slept slapped, verse burst versed, victor viktor, attendance attendants, barrel beryl, decrease decreased decrees, fears peers pierce fierce piers
        pierced pearce, jam gem jem, rat wrath ret rhett, shine shined, von vaughan vaughn, apologize apologise apologized apologised, ash ashe, buyers byers,
        embrace embraced, flew flu, imposed impose, marvel marble, michelle michel michele, neil neal nil kneel neill neale, planes plains, reaches richest
        riches, reaches riches, retain retained, sheets shits, teens tins, thou dow tao dao, bacon vacant, cattle kettle, compromise compromised, harbor
        harbour, incidents incidence, morris maurice mores, rachel rachael, stake steak, strain strained, tackle tackled, welsh welch, wrapped raft, beans
        vince bins, blank blanc, cow cao, curve curb, depressed depress, eddie eddy edie addy, fifteen fifteenth, genes jeans, horn horne horned, lean lynn
        lin leaned lynne lien lyn linn lint lind, mason maison, muscles mussels, patrol patrolled, pearl perl, pig fig, revised revise, stairs stares, vincent
        vinson, arrow aero, breach breech, disc disk, eaten ethan eaton eton, fitted pitted, guilt guild gill gil gilt, keen kin keane qin keene, mere mir,
        owe ohh aux eau, sterling stirling, theft tapped taft, authorized authorize, eleven eleventh, ham hem hamm, rev rab, sri shri, tends tense tens tents
        tenths, tribe thrive, canon cannon, catherine katherine, cups cuffs, grip grief, humble humbled, neighbor neighbour, noon noone, pairs fares fairs
        pears, parish perish parrish, sergeant sgt sargent, backs vex vexed, cam chem kam, dennis denis, faithful fateful, fitting pitting, honored honoured,
        ore orr oar hors, polls poles folds, sang zheng seng, tales tails, bee bea vee, cult cul cull culled, dairy derry, drill drilled, karen karan, leak
        lick leek, lucas lukas, marcus markus, meter metre, rogers rodgers, todd tod, bud budd, chick cheek, coke koch, enhanced enhance, essays assays, freak
        prick frick, hughes hues, laughs laps lapse lapsed, lords lourdes, obsessed obsess, pets paths fats pats, poison poisoned, presidents precedents,
        rebel revel rabble, rebel rebelled, tooth toot, torn thorn thorne, wears wares, assess assessed, burger berger, curse cursed, displays displaced
        displace, drain drained, hostile hostel, lucy lucie, nest ness nes, penny fanny fannie penney, petty fatty patty petit patti, ports forts, scan
        scanned scant, specialized specialize, sunny sonny, toe tow, bailey bayley, cheat chit, chile chili chilly, demon daemon, doll dahl dol, fiber fibre,
        fried freed, linda lynda, packing pecking, pronounced pronounce, pulse pulsed, queens quince, ripped rift, alter altar, diagnosed diagnose, dylan
        dillon, embarrassed embarrass, filing piling, fled plaid, foul fouled fowl, graph graf graff, hack heck haq, hannah hanna hana henna, wallace wallis,
        blonde blond, brooks brookes, clips cliffs, echo eco, induced induce, jesse jessie jazzy, joins joints, puerto porta, resigned resign, strengthen
        strengthened, bennett bennet, chapel chappell, fork pork, harold herald, headline headlined, kenny canny kenney, nicholas nicolas, phillips philips,
        ranch wrench, socks sox sachs, tires tyres, tribes thrives, bizarre bazaar, bounce bounds bounced, carol carroll carole, doug dug, fisher fischer
        fissure, gauge gage, goat goethe, helmet helmut, lamb lam lem, paths pads feds, possess possessed, rider ryder, stakes steaks, advisor adviser, bail
        veil vale bale bailed veiled vail valle, brandon brendan brendon, cal kal, characterized characterize, derek derrick, hugh hue, hugh yoo yew, liquor
        liqueur, loser looser, pulls fools pools, rumors rumours, salmon salman, seller cellar, sheer shear, void boyd, wheat wit whit witt, wheat whit, whip
        weep whiff, whip whiff, wrist reese rhys rees reece, betting batting vetting, chan chen chant, coup coo koo coups, defended depended, ensuring
        insuring, indie indy, leaked licked, pause paws paused, protesters protestors, puppy puffy, slice sliced, clause claws claus, dancer denser, deaf depp
        dep, founding pounding, julian julien, neat knit nit, pigs figs, probe prob, sore soar, steep stiff, stevens stephens, adapt adept, cart carte, claire
        clare clair, compiled compile, cord chord, lauren laurent loren, martha marta, pond fond font pont pon, raymond raman, stepping staffing, wade
        weighed, whale wail, amber ember, armor armour, caution cautioned, clan klan, glenn glen gland, hers hurst hearst hirst hearse, jackie jacky,
        therapist therapies, thorough thoreau, thorough toro, varying burying, assembled assemble, beaches bitches, canvas canvass, canyon kenyan kenyon,
        commands commenced commence, curry currie, enforce enforced, eyed eid ide, katie katy, melt mel mal, oath oat, pillow philo, puzzle puzzled, rapper
        wrapper, renowned renown, theirs dares, toast toes, wreck rack rec, ballet valet, bargain bargained, blend bland, businessman businessmen, chi kai
        cai, critic critique, depot defoe, distress distressed, frederick frederic, kane cane cain caine kaine, lily lilly lili, missiles measles, plea flee
        flea, reagan regan, sigh psi sai, sixteen sixteenth, spends spans spence, tracked tract, barnes barns, citing sighting, cox cocks, gum gmbh, idol
        idle, lou lieu loo lew, masses messes, modeling modelling, sep sap zap, spice spies spiced, squeeze squeezed, themed teamed, thrilled thrill, varies
        berries, vibe vive, begging bagging, bloom blum, bore boar boer, bundle bundled, descent dissent descend, dial dialed, han hon hahn, kay quay kaye,
        leicester lester, miners minors, neighborhoods neighbourhoods, noah noaa, offended appended, perth firth, regiment regimen, sensors censors, betty
        bette, boo vous, enrolled enroll, hail hale hailed, heroin heroine, ins inns, marco marko, outline outlined, sensor censor, showcase showcased, wax
        waxed, aerial ariel, amazed amaze, catalog catalogue, christine kristin, glance glands glanced, mitch mich, mod maude maud, sphere spear, stare stair,
        toss tossed, analyzed analyze, angles engels, bells belts, eva ava, eva iba, jeffrey geoffrey, leslie lesley, peanut pinot, riley reilly, shepherd
        shepard sheppard, sued soothe, tory tori torrey, allah alla, behaviors behaviours, economies economist economists, frog prague, fry pri pry frye,
        hawks hawkes, jenny jennie, lacks lax lex, monroe munro, moss mos, phrases praises, rex racks wrecks, thirteen thirteenth, touring turing, weaker
        wicker, willie willy, abbey abby abbie, baron barren barron, beatles beetles, candle kendall kendal, fourteen fourteenth, header heather, kurt curt,
        leaks licks, lil lille, terrace terraced, whistle weasel, alley ellie allie elie alli, beverly beverley, bids beads, burke bourke, chicks cheeks,
        endorsed endorse, hayes haze haste hays, inclined incline, jew jus joo, maya maia, messy massey, molly mali mollie, neighboring neighbouring, pros
        prose froze, repeal repealed refill, seventeen seventeenth, theaters theatres, wee wii, woo whew, zip sip, ahh awe, baptist baptists, breeze brees,
        coral choral, fulfill fulfilled fulfil, greens grins, joyce joys, lime lyme, mickey micky, mistress mistrust, mon moan moaned, mon mont monde, owed
        ode, stunt stunned stun, weights waits, aired erred, bait beit, bets bats baths vets betts, brighton brighten brightened, correspondence
        correspondents, defendants dependence dependents, governed govern, halls halts hauls, lang lange, levy libby, mock mach, para farah farrah, peterson
        petersen, spit spieth, threads treads, yell yelled, disclose disclosed, exile exiled, grill grilled grille, hut haute, pains paints panes, que queue
        cue kew kyu, rains reigns reins, robbie ravi robby, sellers cellars, spill spilled spilt, swan swann, travelers travellers, vic beak vick baek, boil
        boiled boyle, borough burrow, cone cohn, diane dianne, entertain entertained, innocence innocents, isle aisle, katherine kathryn katharine, licenses
        licences licensees, mick mic meek, newman neumann, refined refine, reinforced reinforce, thieves thebes, utilized utilize, calvin kelvin, christina
        cristina kristina, comprised comprise, confess confessed, confined confine, fraser frazer, kilometers kilometres, lace lays laced, louder lauder, nap
        knapp, pardon pardoned, rooted routed, surge serge, tracy tracey, whoa woe, alt ahl, barber barbour, detained detain, eclipse eclipsed, eighteen
        eighteenth, hawk hawke, honorable honourable, lindsay lindsey, nets nats, pony phony, shah sha, spoil spoiled, stephanie stefani, temper tamper, venus
        venous, aligned align, boeing bowing, caesar cesar scissor, cans cannes, crow crowe cro, flush plush, madame madam, marion marian, minimize minimized,
        pins fins finns, predominantly predominately, ribs reeves, trusts thrusts, bites bytes, counselor counsellor councilor, elliott elliot eliot, hid
        heed, hips heaps, imprisoned imprison, judy judi, stained stain, stall stalled, vendor bender, abbott abbot, allison alison ellison, dorothy doherty,
        flynn flint, kits keats, paired fared, simmons siemens simmonds, tenant tennant, whiskey whisky, commanded commended, connor conner, crawl crawled,
        matthews mathews, mcdonald macdonald mcdonnell, mold mole mould, recognizing recognising, relieve relive, vein vain bane bain vane, brooke brook,
        bypass bypassed, claude clawed, dev dab deb, foil foiled, freddie freddy, gardner gardiner, nineteenth nineteen, ooh oooh, pinch finch, pots potts,
        reckon reckoned, summoned summon, unveiled unveil, veins baines, advertised advertise, bind vine, bowls bolts volts bowles, gallon gallant, gems jams,
        kashmir cashmere, knox knocks, mesh mash, paypal papal, realizes realises, summers somers, tray trey tre, bella bela, drowned drown, eli ely, favors
        favours, frightened frighten, hedge hajj, liu lieu, palette palate pallet pellet, postponed postpone, recognizes recognises, rust russ rus, sofia
        sophia, tumblr tumbler, analog analogue, chang cheng chiang, coil coiled coyle, crafts craps, das dost, dis diss, disgrace disgraced, dixon dickson,
        excel excelled, flex plaques flax, gases guesses, gases guesses, greet grit, magnet magnate, myers meyers, pearson pierson, regain regained, resemble
        resembled, rumor rumour, sacked sect, saddle saddled, schmidt schmitt, weakened weaken, yen yan, brace braced, caption captioned, compelled compel,
        concealed conceal, damon daemon, disguise disguised, ernest earnest, lust luz, motto moto, owes ost, raining reigning, razor racer raiser, realization
        realisation, salvador salvatore, steals stills steels, tate tait, tile tiled, trusting thrusting, vanished banished, verb verve, barred bard, boulder
        bolder, cyprus cypress, emphasized emphasize, klein kline cline, litter liter, mag meg, ned nad, scripts scripps, sleeps slips, slick sleek, teresa
        theresa, tore thor tor torre, akin aiken, bieber beaver, boulevard blvd, christie christy christi, chronicle chronicled, corey cory, expelled expel,
        gays gaze gazed, leaking licking, limb lim, porsche portia, pos pas paz foss, ronnie rani ronny, variants variance, vows bows, apt aft, bali volley,
        blaze blazed blaise, chalk chock, dos dawes, flyers fliers pliers, grim grimm, insured ensured, meyer meier, moist moyes, mustard mustered, patterson
        paterson, plaque flak flack, ramsey ramsay, sewing sowing, shin sheen sinn, titan tighten tightened, troop troupe, archaeological archeological,
        bending vending banding, breeds breathes, chic sheikh sheik, clone cloned, gerard girard, mans mens, mets mats metz, obese abyss, piper pfeiffer, reg
        rag, trustee trusty, zhang sheng, bart barth, benefited benefitted, carlton carleton, dove dub, garrett gareth garret, harness harnessed, intern
        interned, kathy cathy, malicious militias, nikki nicky nicki niki, partition partitioned, prayed frayed, rafael raphael, randall randle, richie
        ritchie ricci, ripe rife, savior xavier, scenic cynic, bbq barbecue, bonnie bonny, chew chu choo chou chiu, deutsche deutsch, dire dyer, eng ang,
        erase erased, hoffman hoffmann, manly manley, perez peres, roland rowland, scares scarce, spears spheres, stumbled stumble, suppress suppressed, tara
        terre, zoe zoey, crest crass, dang deng, elf alf, fuzzy fussy, hague haig, herman hermann, intervene intervened, jules jewels, kirby curvy, laurie
        lori lorry, mae mei, maze maize mace mays mais, signaling signalling, undermine undermined, veto vito, baton bhutan, births berths, cocoa coco koko,
        cozy cosy, fibers fibres, flank plank planck, flare flair, gus gust, kerr cur, kitten keaton, knicks nicks nix, lender lander, nile niall, pedal
        paddle, pillar filler, pitches peaches, pledged fledged, poly polly folly, pup puff, quarantine quarantined, restraint restrained restrain, swell
        swelled, valleys belize bellies, wig whig, advisors advisers, attic ethic, carmen carmine, carrots carats, dicks dix, edmund edmond, ella ala ela, gee
        jee, leftist lefties, philly filly, refrain refrained, reproduce reproduced, stationary stationery, warp wharf, carrot carat, compressed compress, dim
        deem diem, esther ester astor aster, fuse fused, fuss fuzz puss pus, gale gail gayle gael, gorilla guerrilla guerilla, lena lina, mohammad mohamed,
        peasant pheasant fastened fasten, pillars fillers, renting ranting, ridden redone, rudy rudi, sanctioned sanction, savannah savanna, sexist sexes,
        surpassed surpass, sweets suites, tally telly tele, vile bile, wrecked racked, colts coles coals colds, deborah debra, decks dex dax, hansen hanson
        henson, moose mousse, reps wraps raps, rosie rosy, toughest tapas, attain attained, discs disks, duh dah, elaine alain, fences fancies, fetus fittest,
        kathleen caitlin, mao mau, mare mer, mystic mystique, osborne osborn, pam femme, praising phrasing, sylvia silvia, thicker ticker, tis tease teased
        tees teas, viking biking, weber webber, brit britt, browse brows, fearing peering, highs heist, isa issa, juliet juliette, mackenzie mckenzie,
        overhaul overhauled, pratt fret, rib reeve, roth wrought, slender slander, spec speck, supervised supervise, baba bubba, begged bagged, casts castes,
        cheryl sheryl, duct ducked, flyer flier, gina jena, gomez gomes, isles aisles, nichols nicholls, orphan orphaned, passions fashions, peyton payton,
        scissors caesars, tang thang, wrapping rapping, arse ares, aus oust, edison addison, erie eerie, hobbies hobbes, hog hogg, irwin erwin, isabel
        isabelle, ripping reaping, seeded ceded, traveler traveller, undo undue, vines binds, bun bunt, discrete discreet, docks docs, earns ernst, endeavor
        endeavour, erica erika, freaks pricks, jaws joss, lennon lenin, lettuce lattice, macmillan mcmillan, oppressed oppress, psalm som, recycled recycle,
        rue roux, stevenson stephenson, tanner tenor, thugs tugs, aires aries, bowel vowel, diarrhea diarrhoea, disposed dispose, harassed harass, heater
        hitter, jensen jansen janssen, kara cara, lore lor, plum plumb, poe foe pho, prevail prevailed, rooting routing, deferred differed, dolly dali, dryer
        drier, hussein hussain, jenna jana, mcgregor macgregor, misuse misused, poo foo pooh, shelley shelly, sonia sonja, stroll strolled, waved waived, zeus
        zoos sous sues seuss, adolescents adolescence, almond aman, amused amuse, bach bok bock, bryce brice, chevy shabby, cues queues, marvelous marvellous,
        pawn fawn, persist purses, recess recessed, sneakers snickers, suspense suspends, tempered tampered, arent aren, aura ora, chuckle chuckled, curl
        curled, dart darth, denim denham, dickens deacons, encyclopedia encyclopaedia, harden hardened, henri ori, horace horus, howe hao, mounts mounds, nora
        norah, pep pap, robe rove, rye wry, vita vitae, airs heirs ayres, bauer bower, boast bows bose, brandy brandi, cecil sizzle, chemist camus, judgments
        judgements, merrill meryl, nico niko, rappers wrappers, stripe strife, tae tay, wiley wylie wily, annex annexed, badges veggies, birch burch, buckle
        buckled, chords cords, cobb cob, crippled cripple, damien damian, despise despised, dispersed disperse, inexperienced inexperience, legged lagged,
        mckay mackay, moe mow mau, overdue overdo, reconcile reconciled, schwartz schwarz, shortened shorten, tug thug, alonso alonzo, axle axel, brag bragg,
        chanel janelle, dine thine dined, enlightened enlighten, loot lute, murdoch murdock, odor odour oder, overturned overturn, parrot ferret, reopened
        reopen, sergei sergey, shuffle shuffled, antiques antics, becker backer, deter dieter, foreigner forerunner, francs franks pranks, gonzalez gonzales,
        haley hayley hailey, lama llama, mclean maclean, pianist pianos, propelled propel, raptors rafters, schultz schulz, stew stu, sunni suny, wrestle
        wrestled, yates yeats, cleanse clans cleansed, concord concorde, denounced denounce, friedman freedman, halves habs haves, heightened heighten, leah
        lia, slit sleet, carlisle carlyle, cylinders zealanders, jeez geez gist, levine levin, ponds fonts ponce, privy freebie, shi shih, sleeper slipper,
        stabilize stabilized, swat swath, tangled tangle, zion scion, boon boone, donuts doughnuts, fallon felon, farrell ferrell, hacks hex, kramer cramer,
        marquis marquee, pong fong, scrambled scramble, sew sow, spawned spawn, blackmail blackmailed, cannons canons, customized customize, dani donnie
        donny, duly dooley, gould ghoul, parted partied, pow pao fao, riddle riddled, roach roche, sloan sloane, sniff snip, bridget brigitte, chaplain
        chaplin, chow chao ciao, daryl darryl darrell, elle ell, fists feasts, generalized generalize, limp lymph, mourn morn mourned, nielsen neilson, pharma
        parma, poised poise, shack shaq, sulfur sulphur, tripped thrift, vivian vivienne, whack wack, ascent ascend assent, broom broome, chiefly cheaply,
        decker dekker, eater ether, frying prying, hoc hock, morrow moro, redesign redesigned, ver burr, axes exes, carve carb, constrained constraint
        constrain, coop coupe, emmanuel emanuel, genie ginny jeannie, hoop hoof, immersed immerse, maj madge, mustache moustache, populous populist populace,
        seeker sicker, stacey stacy, tumble tumbled, weeping whipping, carlson karlsson, convened convene, crabs krebs, feng fang peng pang, kimberly
        kimberley, oats oates oaths, optimized optimize, peril feral, rebirth revert, sherry cherie, traverse travers traversed, traverse traversed
    """

/** Common words that turn into nothing at all when those sounds are swapped, such as "forty" and "porty". */
internal const val SWAPPED_SPELLINGS =
    """
        have there other first very before never something every find another without family left different having thought however government anything
        everything live believe service everyone following together five health within friends information video others given half often death food office
        south several university friend leave north either future third whether development form further services yourself although fire living phone
        available final former front himself self field mother thinking fight force beautiful above film perfect private view event finally average movie
        performance received themselves giving provide value evidence follow lives official save whatever david drive federal forward review various brother
        chief football vote amazing involved itself november french cover events financial foreign seven crazy difficult figure safe version earth forget
        followed professional truth visit february growth officer river specific effect funny moving provided conference difference moved california female
        individual previous travel positive throughout forces leaving significant favorite levels movement photo safety definitely friday heavy author
        developed families features finished floor physical successful active civil defense africa effort fighting activities finish thus driving facebook
        fish overall professor effective effects fully advice eventually lived theory avoid environment executive foot officers therefore weather activity
        division evening freedom interview offered finding northern powerful receive serve traffic wonderful benefits everybody famous investment southern
        covered forced fourth fresh mouth photos previously surface views african benefit failed fashion feature fund profile village authority follows
        foundation individuals served healthy method obviously provides strength arrived firm improve leaves movies negative prevent removed television videos
        advantage fifth function gift herself influence thinks efforts length neither software thousands alive birthday florida vehicle volume believed
        conversation develop driver farm investigation thoughts variety violence youth discovered evil forever funds lovely magazine offers reference figures
        forms victory afternoon citizens clothes failure festival fuel massive providing transfer useful valley zone advanced alternative fantastic feelings
        governor remove steve afraid environmental filled fixed forest profit proof behavior brothers expensive native survey formed girlfriend methods
        officials performed soft affairs confirmed device factor platform saved scientific values comfortable developing everywhere facilities falling perform
        relatively advance confidence finance focused revealed specifically affected aircraft approved conflict factors fault films flowers friendly phase
        revenue thousand votes authorities coverage falls false fired forgot funding identified obvious vision whenever zero delivered ourselves serving theme
        thursday unfortunately vehicles virginia voted voting wave breakfast conservative draft familiar finds improved perfectly referred relevant creative
        facility fields info offering reserve affect boyfriend careful delivery deserve devices folks moves pacific receiving saving universe definition favor
        flag frame heaven recovery reviews achieve afford competitive favourite fruit navy prefer representative shift defined drivers exclusive frequently
        golf hopefully identify kevin manufacturing performing perspective revolution severe victim victims catholic deliver factory relief bathroom driven
        heavily refused significantly soviet anniversary attractive francisco invited officially reform suffering breath brief differences fantasy
        representatives suffered survive theatre therapy covers defeat defence valuable wealth approval convention equivalent fairly fingers ford functions
        lift monthly stephen visited visual achieved authors davis effectively extensive formation fought improvement philosophy universal visitors finger
        involving offices relative clothing confused divided everyday fishing format healthcare impressive loving province adventure atmosphere awful belief
        carefully infrastructure offensive poverty qualified sensitive server violent voters administrative covering discovery enforcement featuring finals
        flash formal formula governments informed jeff phones photography refer respectively successfully arrival dave featured fiction savings victoria
        visiting avenue believes confident farmers helpful iphone liverpool pizza reveal welfare afterwards behalf efficient flower nervous philadelphia
        references solve vegas virus whoever evolution foods telephone confirm convinced forgotten pennsylvania throwing vacation bother citizen discover
        fallen figured fitness francis friendship lifetime narrative observed physics reflect refuse serves visible arizona arrive defensive efficiency
        females findings firms forum gifts oxford sixth valid vital fraud funeral improving matthew reverse survival waves achievement behaviour comprehensive
        divorce drove frequency initiative interviews microsoft objective privacy profits threatened transferred universities dozen fancy grateful leather
        manufacturers movements preferred referring removal twelve versions virgin voices wolf athletes commonwealth deserves fame flood investors involves
        photographs progressive reveals veterans brave conservation difficulty ethnic fleet fuckin fundamental infection proven uniform wildlife aggressive
        diversity faculty feedback fighter frozen innovation invest legislative mothers painful sufficient survived versus virtual define favour fewer footage
        investigate jonathan slave vietnam viewed affair collective conversations craft devil failing finishing fortune invite involvement phrase physically
        rivers throat visits certificate default derived fifty followers framework funded furniture lifestyle overseas performances philippines recover
        sacrifice volunteers worthy breathing drives feeding filter involve nazi netherlands peaceful philip photographer prevention revenge satisfied
        volunteer cleveland firing frequent gathered improvements investments overcome traveling vessel wherever breathe classified controversy convince
        federation fiscal intervention offense refugees removing venture virtually beliefs conventional focusing forgive gathering nevertheless recovered
        refers seventh vary venue artificial beneath conversion diverse divine exclusively fastest formerly functional gather grandfather harvard lazy
        modified naval professionals steven actively afghanistan brazilian certified chef civilian controversial denver differently furthermore graphic
        invasion photograph reviewed switzerland affordable briefly christopher developers developments evans fever fluid motivation oliver outfit productive
        reserves safely thailand theories viewers advocate clever converted detective difficulties evaluation farming fifa fighters flights forcing forming
        franklin fred gravity investigations manufacturer phoenix playoffs slavery transformation veteran vulnerable wealthy bronze convicted developer flesh
        flip forty influenced privilege relatives vessels villa volumes confusion emphasis ethics fights filming graphics invested jennifer nerve netflix
        overnight platforms preserve qualify receives respective slaves themes threatening uncomfortable advisory classification consecutive devoted floating
        identification physician reserved rifle rival significance verse victor vintage aviation beloved defeated invented keith reflection resolve
        revolutionary surveillance trophy unfair villages affects arriving infinite marathon marvel moreover perceived satisfaction sheriff travelling
        vancouver vocal adventures believing convenient earthquake finest harvey inform lovers mathematics portfolio productivity southeast swift vegetables
        vertical violation buffalo conservatives conviction curve deserved farms fifteen grandmother inflation inventory investigated invitation justify
        meaningful motivated northwest provision thunder vincent activist activists availability dozens fascinating financing flexible haven infected
        manufactured murphy observation phenomenon playoff profession protective providers valve visa athletic dive divide eleven excessive feminist governing
        interface preventing provisions reflected unfortunate variable victorian arrives athlete catherine cognitive convert defender divisions handful
        investing overview pathetic preference reflects selfish voter advantages archives citizenship civilians cliff conflicts facial faithful fatal
        innovative lifted novels provider ralph resolved severely southwest survivors delivering evolved fixing flags forecast governance influential
        invisible olive prevented receiver safer servant thoroughly vacuum variations advances approve beneficial confirmation elephant fabric fabulous fairy
        fathers focuses fold freak frustrated inevitable investigating myth objectives overwhelming provincial solved throws transformed unbelievable
        underneath variation viewing viral wives affecting altogether avoided avoiding chiefs cruz ethical flame forests freely fruits horizon magazines ninth
        preserved saves valued achievements deficit fiber filmed halfway intensive interactive lifting northeast observe reforms revenues smartphone specified
        traveled effectiveness frankly freezing graph influences medieval oven rhythm savage servers sophisticated supportive thesis travels warfare withdraw
        withdrawal alternatives authentic divorced finale flavor floors freaking invention magnificent mathematical nevada nonetheless physicians strengthen
        thanksgiving transform achieving conferences elevated executives flames harvest identifying navigation paragraph passive phillips profitable provinces
        servants surviving thereby threshold vampire varied verdict aesthetic algorithm bizarre confusing convenience diving enthusiasm environments favorites
        fisher flexibility fridge functioning fusion initiatives justified nerves observations refuses surfaces transfers voltage width activated advisor
        creativity evaluate formally frames nephew preservation privately qualifying shifts sympathy theoretical travis visitor vitamin void voluntary wolves
        behave civic distinctive firmly flour geneva interviewed java jefferson surveys survivor telegraph vaccine vinyl affiliate alfred cathedral deaf
        evident facilitate failures fossil freight infant interference offset perfection refusing solving stevens vector violations whatsoever archive
        financially freshman furious geography hazard irrelevant manufacture nashville oval prophet referendum refugee satisfy shifted shifting stanford
        travelled vienna certification configuration convincing explosive flooding fortunate fortunately foundations frontier frustrating frustration
        geographic harmful incentive inclusive infections performs revealing therapist thereafter variables varying affiliated bothered canvas defining
        enforce florence forbidden fraction infantry investor preview puzzle revelation stuffed theirs triumph viable advocates czech defenders elevator
        factories feast finland frederick philosophical relieved reservation rivals salvation sensitivity sovereign specifications supervisor synthetic
        terrifying varieties fashioned feared float motive nazis overtime refund squeeze supervision terrified themed threaten varies vegetable verified vibe
        virtue wifi workforce zombie automotive battlefield butterfly davies governors offended orthodox overhead reflecting revival satisfying sleeve
        sullivan thankful venezuela venice vladimir wizard affection athens beautifully cardiff demographic forgetting gaza lengths notification nova
        professors reviewing theology velocity venues amazed anthem drafted feminine firearms fountain fury observer offshore plaza refuge sheffield sophie
        sphere thirds verbal violated vocals advocacy aftermath confidential elevation finances finishes framed fucks griffin horizontal individually
        inevitably jeffrey kenneth pharmaceutical reservoir shaft terrific trafficking vault vince withdrawn adverse behaviors biography destructive develops
        farewell feeds fist foolish gifted memphis perspectives phrases positively prevents profiles roosevelt thirteen voyage belfast carved confession
        dolphins ferguson ferrari filters fourteen headphones incentives interfere investigators juvenile leverage overwhelmed performers preferences
        qualification qualifications reversed selective stressful uniforms verify villain abusive beverly conceived dissolved extensively festivals forehead
        foreigners forgiveness graves hypothesis informal pharmacy prospective seventeen theaters unified vague advancing behavioral carnival cooperative
        curves defines delivers envelope fade fatigue fellowship fictional fragile fringe fulfill inviting ivan lethal lively nonprofit operative referee
        sovereignty surf trevor yourselves averaged brotherhood clarify defendants devastating farther favorable feminism flaws forums freed geographical
        governed governmental heavier ivory lengthy levy successive therapeutic vietnamese volleyball advertisement atmospheric catholics confirms confronted
        crawford devon enthusiastic envy felix futures knives louisville norfolk recovering rifles synthesis testify travelers vanilla vermont violet
        activation afghan afterward breakthrough calif convey differential evaluated fireworks flown floyd freeman investigator justification katherine
        livestock mafia notified olivia outfits oversight panthers phases photographers refined refreshing refusal reinforced shave straightforward strengths
        thieves thoughtful vicious victories vikings vodka zoom athletics bibliography calvin collectively confess confined definitions discovering dividend
        drift enzyme evolutionary fellows fragments fraser fuels infinity methodology modifications offerings overlooked quiz rainfall revision strengthening
        testified timothy verses vocabulary worthless advancement algorithms alternatively elephants flee forbes forwards healthier infectious inferior
        privileged sofa southampton stephanie sympathetic venus cavalry colorful confront davidson decisive decorative definitive evolve filthy freestyle
        microwave performer primitive providence reproductive retrieved rivalry sufficiently thankfully twentieth vacant vicinity warmth devils efficiently
        enforced explosives faction fascist feathers fixtures flooded hopeful modify northwestern offenders phillip reservations springfield starving
        subjective vatican vendor buffer collaborative constructive conventions definite depths developmental dorothy elvis fertility floods flynn foam folded
        foremost forge invalid phantom photoshop prevalent python seventy specify turnover variant vegetarian vernon visibility africans bravo certificates
        clifford comparative defects delightful evolving fairness favored felony flats flint floral fortress fulfilled fundamentally insufficient interval
        matthews modification observers offspring pathway relieve silva softly symphony theological undercover vegetation velvet vendors viewer zombies
        activate factions foil formats freddie heavenly horrific infants lifts minecraft nineteenth phenomenal philippine photographic privileges
        professionally shelves turf unveiled vaccines veins ventures visions voiced volcano zach advertisements bluetooth bradford dwarf finite flagship
        forensic forthcoming identifies improves infamous lifelong myths naive observing perfume relevance samantha selfie spacecraft specification thickness
        threatens valuation veterinary villagers violate vivid waving briefing comfortably evacuation falcon favors fernando frequencies frightened gavin
        groove interventions invaded offline offs overweight phenomena renovation reverend seizure sofia sweetheart thereof thirsty transferring vanity violin
        worthwhile asthma averaging confessed converting covenant crafts devotion discoveries ethiopia ethnicity eventual faded firstly fluids franco
        inflammation innovations metaphor motives notify preserving quantitative revolt thigh uncovered unsuccessful vine violating viruses zimbabwe artifacts
        confrontation devastated empathy feasible flawed forged heavens inflammatory microphone mouths natives perceive philosopher photographed radioactive
        removes sacrifices salvador strive surfing unfinished unhealthy unlawful vanessa verb versa volatile voluntarily withdrew calf convictions defeats
        defenses directive disadvantage friction fulfilling hazardous infrared invites irving observatory preferably prophecy respectful severity stove
        theorem vista volcanic alphabet boulevard captive confederate dividends ethan evaluating everton flora folding fracture functionality offender overlap
        responsive sleeves sophia validity variants varsity verification vulnerability whichever wrath
    """

/** What was heard and what was meant, for words that hardly ever come up in a pitch. */
internal const val RARELY_MEANT =
    """
        pew/few pee/fee pri/free prix/free porte/fourth dat/that dis/this ting/thing tings/things dey/they puns/funds pund/fund pursed/first boater/voter
        boaters/voters bery/very barrie/very boyce/voice dere/there dem/them pinance/finance pinancial/financial plood/flood ploods/floods pish/fish pis/fish
        eber/ever ober/over gib/give gibs/gives libs/lives hab/have purst/first pirst/first
    """
