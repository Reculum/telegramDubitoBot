
import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.model.Update;

import java.util.List;

public class updatesProcessor implements UpdatesListener{

	private botLogic brain;

	public updatesProcessor(TelegramBot bot){
		this.brain = new botLogic(bot);
	};

	@Override
	public int process(List<Update> updates){

		//avoid processing nothing!
		if (updates.size() == 0){return UpdatesListener.CONFIRMED_UPDATES_ALL;}

		for (int k = 0; k < updates.size(); k++){

			Update currUpdate = updates.get(k);

			if (currUpdate.message() != null){
				
				long userId = currUpdate.message().from().id();

				boolean allowedUser = brain.usernames.containsKey(userId);

				if (allowedUser){

					String currCommand = brain.findCommand(currUpdate);

					if ( !(currCommand == null) ){
						
						brain.executeTextCommands.get(currCommand).accept(currUpdate);

						System.out.println(brain.usernames.get(userId) + " executed a " +
										   currCommand + " command!");
					}


				}			
			
			}		
		}		

		return UpdatesListener.CONFIRMED_UPDATES_ALL;		
	}
	
}
